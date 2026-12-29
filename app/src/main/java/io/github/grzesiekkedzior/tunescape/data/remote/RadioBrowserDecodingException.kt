package io.github.grzesiekkedzior.tunescape.data.remote

import java.io.IOException

/** Catalog decoding failure with a fixed message and no upstream parser diagnostics. */
internal class RadioBrowserDecodingException(val kind: Kind) : IOException(kind.description) {
    enum class Kind(val description: String) {
        INVALID_SIZE("The Radio Browser response size is outside its permitted range."),
        INVALID_UTF8("The Radio Browser response is not valid UTF-8."),
        INVALID_JSON("The Radio Browser response contains invalid JSON or Unicode."),
        INVALID_ROOT("The Radio Browser response root must be an array."),
        INVALID_RECORDS("The Radio Browser response contains no acceptable records."),
    }
}
