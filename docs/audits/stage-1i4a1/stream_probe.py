"""Bounded read-only evidence. Python 3 standard library and local ffprobe only."""

import argparse
from concurrent.futures import ThreadPoolExecutor
from datetime import datetime, timezone
import http.client
import ipaddress
import json
from pathlib import Path
import re
import socket
import ssl
import subprocess
from time import monotonic
from urllib.parse import urlencode, urljoin, urlsplit, urlunsplit


CATALOG = 'https://de1.api.radio-browser.info'
USER_AGENT = 'TuneScape-Android-CompatibilityAudit/1'
REDIRECTS = {301, 302, 303, 307, 308}
HEADERS = ('content-type', 'content-length', 'content-range', 'accept-ranges', 'transfer-encoding',
           'content-encoding', 'icy-br', 'icy-metaint', 'retry-after', 'server')
OWNER_NAMES = ('Onda Cero Madrid', 'esRadio Madrid')
CAP = 32_768


def public_url(url):
    if any(c.isspace() or ord(c) < 32 or c == '\\' for c in url):
        raise ValueError('invalid characters')
    parts = urlsplit(url)
    if parts.scheme not in ('http', 'https') or not parts.hostname or parts.username is not None:
        raise ValueError('unsupported origin')
    if '.' not in parts.hostname and ':' not in parts.hostname:
        raise ValueError('unqualified name')
    return parts


def redact(url):
    try:
        parts = public_url(url)
        path = re.sub(r'(?<=/)[A-Za-z0-9_-]{20,}(?=/|\.|$)', '[redacted]', parts.path)
        return urlunsplit((parts.scheme, parts.netloc, path, '[redacted]' if parts.query else '', ''))
    except ValueError:
        return '[rejected address]'


def fetch(url, limit, ranged=False):
    """Use one validated numerical peer per hop. Never hand a network URL to ffprobe."""
    trace = []
    seen = set()
    for _ in range(4):
        hop = {'url': redact(url)}
        trace.append(hop)
        start = monotonic()
        connection = None
        response = None
        try:
            parts = public_url(url)
            port = parts.port or (443 if parts.scheme == 'https' else 80)
            if url in seen:
                raise ValueError('redirect cycle')
            seen.add(url)
            addresses = {entry[4][0] for entry in socket.getaddrinfo(parts.hostname, port, type=socket.SOCK_STREAM)}
            if not addresses or any(not ipaddress.ip_address(ip).is_global or ipaddress.ip_address(ip).is_multicast
                                    for ip in addresses):
                raise ValueError('nonpublic DNS answer')
            peer = sorted(addresses, key=lambda ip: (':' in ip, ip))[0]
            hop['dns_ms'] = round((monotonic() - start) * 1000)
            hop['peer'] = peer
            hop['phase'] = 'connect'
            connection = http.client.HTTPConnection(parts.hostname, port, timeout=5)
            connection.sock = socket.create_connection((peer, port), timeout=5)
            if parts.scheme == 'https':
                hop['phase'] = 'tls'
                connection.sock = ssl.create_default_context().wrap_socket(connection.sock, server_hostname=parts.hostname)
                hop['tls'] = connection.sock.version()
            headers = {'User-Agent': USER_AGENT, 'Accept-Encoding': 'identity', 'Connection': 'close'}
            if ranged:
                headers['Range'] = f'bytes=0-{limit - 1}'
            path = parts.path or '/'
            if parts.query:
                path += '?' + parts.query
            hop['phase'] = 'headers'
            connection.request('GET', path, headers=headers)
            response = connection.getresponse()
            hop.update(status=response.status, headers={k: response.getheader(k) for k in HEADERS if response.getheader(k)},
                       headers_ms=round((monotonic() - start) * 1000))
            if response.status in REDIRECTS:
                location = response.getheader('Location')
                if not location or len(location) > 8192:
                    raise ValueError('missing or oversized redirect')
                destination = urljoin(url, location)
                if parts.scheme == 'https' and public_url(destination).scheme != 'https':
                    raise ValueError('HTTPS downgrade')
                url = destination
                continue
            hop['phase'] = 'body'
            body = bytearray()
            try:
                while len(body) < limit and monotonic() - start < 8:
                    chunk = response.read1(min(4096, limit - len(body)))
                    if not chunk:
                        break
                    body.extend(chunk)
            except (TimeoutError, OSError, http.client.HTTPException) as error:
                hop['read_error'] = type(error).__name__
            hop.update(bytes=len(body), total_ms=round((monotonic() - start) * 1000))
            return bytes(body), trace, url
        except (OSError, ValueError, UnicodeError, http.client.HTTPException) as error:
            # Exception messages and arbitrary response headers can contain secrets.
            hop.update(error=type(error).__name__, elapsed_ms=round((monotonic() - start) * 1000))
            if isinstance(error, ssl.SSLCertVerificationError):
                hop['certificate_verify_code'] = error.verify_code
            if isinstance(error, OSError) and error.errno is not None:
                hop['errno'] = error.errno
            return b'', trace, url
        finally:
            if response is not None:
                response.close()
            if connection is not None:
                connection.close()
    trace.append({'error': 'redirect budget'})
    return b'', trace, url


def catalog(path, values):
    payload, trace, _ = fetch(f'{CATALOG}{path}?{urlencode(values)}', 524_288)
    if not trace or trace[-1].get('status') != 200:
        raise RuntimeError(f'catalog HTTP read failed: {trace}')
    return json.loads(payload)


def describe(data):
    text = data[:256].lstrip(b'\xef\xbb\xbf\r\n\t ')
    if text.startswith(b'#EXTM3U'):
        tags = sorted({match.decode('ascii') for match in re.findall(rb'^#EXT-X-[A-Z0-9-]+', data, re.M)})
        return {'signature': 'EXTM3U', 'kind': 'HLS' if tags else 'M3U', 'hls_tags': tags}
    if text.lower().startswith(b'[playlist]'):
        return {'signature': '[playlist]', 'kind': 'PLS'}
    if text.startswith((b'<!DOCTYPE', b'<html', b'<?xml', b'{')):
        return {'signature': 'document', 'kind': 'text'}
    if not data:
        return {'signature': 'empty'}
    out = {'signature': data[:8].hex()}
    try:
        cmd = ['ffprobe', '-v', 'error', '-protocol_whitelist', 'pipe', '-probesize', str(CAP),
               '-analyzeduration', '1200000', '-show_entries',
               'format=format_name:stream=codec_type,codec_name,profile,sample_rate,channels,bit_rate',
               '-of', 'json', 'pipe:0']
        result = subprocess.run(cmd, input=data, capture_output=True, timeout=6, check=False)
        out['ffprobe_exit'] = result.returncode
        if result.stdout:
            out.update(json.loads(result.stdout))
    except (OSError, subprocess.TimeoutExpired, ValueError) as error:
        out['ffprobe_error'] = type(error).__name__
    return out


def probe(row, child=False):
    url = row['url_resolved'] or row['url']
    body, trace, final = fetch(url, CAP)
    result = {k: row.get(k) for k in ('stationuuid', 'name', 'countrycode', 'state', 'codec', 'bitrate', 'hls',
                                    'lastcheckok', 'lastchecktime_iso8601', 'lastcheckoktime_iso8601')}
    result.update(url=redact(row['url']), resolved=redact(url), exchanges=trace, observed=describe(body))
    if row['url'] and row['url'] != url and row.get('owner'):
        original, hops, _ = fetch(row['url'], CAP)
        result.update(original_exchanges=hops, original_observed=describe(original))
    if child:
        for _ in range(2):
            kind = describe(body)
            tags = kind.get('hls_tags', [])
            if kind.get('kind') != 'HLS' or 'EXT-X-KEY' in tags or 'EXT-X-SESSION-KEY' in tags:
                break
            lines = [line.strip() for line in body.decode('utf-8-sig', 'replace').splitlines()]
            next_uri = next((line for line in lines if line and not line.startswith('#')), None)
            if not next_uri:
                break
            body, hops, final = fetch(urljoin(final, next_uri), CAP, ranged='EXT-X-STREAM-INF' not in tags)
            result.setdefault('child_sample', []).append({'exchanges': hops, 'observed': describe(body)})
    return result


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('sample', type=Path, help='Table of one Radio Browser UUID per line, with optional comments')
    parser.add_argument('output', type=Path)
    options = parser.parse_args()
    owners = {}
    for name in OWNER_NAMES:
        for row in catalog('/json/stations/search', {'name': name, 'hidebroken': 'false', 'limit': 30}):
            if row['name'].strip().casefold() == name.casefold():
                row['owner'] = True
                owners[row['stationuuid']] = row
    requested = [line.split('#', 1)[0].strip() for line in options.sample.read_text(encoding='utf-8').splitlines()]
    for key in filter(None, requested):
        if not re.fullmatch(r'[0-9a-f-]{36}', key):
            raise ValueError('invalid station UUID')
    uuids = [key for key in dict.fromkeys(filter(None, requested)) if key not in owners]
    if not 20 <= len(uuids) <= 30:
        raise ValueError('expected 20–30 distinct sample stations')
    with ThreadPoolExecutor(max_workers=4) as executor:
        rows = list(executor.map(lambda key: catalog('/json/stations/byuuid/' + key, {}), uuids))
        verified = list(owners.values()) + [matches[0] for matches in rows if matches]
        reports = list(executor.map(lambda row: probe(row, child=row.get('owner') is True), verified))
    output = {'utc': datetime.now(timezone.utc).isoformat(timespec='seconds'), 'mirror': CATALOG,
              'owners': list(owners), 'requested_sample': uuids, 'reports': reports}
    options.output.write_text(json.dumps(output, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')


if __name__ == '__main__':
    main()
