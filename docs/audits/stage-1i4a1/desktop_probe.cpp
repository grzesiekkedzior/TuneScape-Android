// Read-only compatibility probe for the matching Qt Multimedia kit.
#include <QAudioBuffer>
#include <QAudioBufferOutput>
#include <QAudioOutput>
#include <QCoreApplication>
#include <QElapsedTimer>
#include <QMediaPlayer>
#include <QRegularExpression>
#include <QTextStream>
#include <QTimer>
#include <QUrl>
#ifdef Q_OS_WIN
#include <qt_windows.h>
#endif

int main(int argc, char **argv)
{
    QCoreApplication app(argc, argv);
    const auto args = app.arguments();
    if (args.size() != 3 || !QRegularExpression(QStringLiteral("^[a-z0-9-]{1,32}$")).match(args.at(1)).hasMatch())
        return 2;
    const auto source = QUrl(args.at(2), QUrl::StrictMode);
    if (!source.isValid() || (source.scheme() != "https" && source.scheme() != "http") || !source.userInfo().isEmpty())
        return 2;

    QMediaPlayer player;
    QAudioOutput output;
    QAudioBufferOutput buffers;
    output.setVolume(0);
    player.setAudioOutput(&output);
    player.setAudioBufferOutput(&buffers);
    QElapsedTimer age;
    age.start();
    qint64 frames = 0;
    int bufferCount = 0;
    int sampleRate = 0;
    bool finished = false;
    const auto finish = [&](const char *reason) {
        if (finished)
            return;
        finished = true;
        QTextStream stream(stdout);
        stream << "case=" << args.at(1) << " qt=" << qVersion() << " result=" << reason
               << " elapsed_ms=" << age.elapsed() << " error=" << static_cast<int>(player.error())
               << " buffers=" << bufferCount << " frames=" << frames << " sample_rate=" << sampleRate
               << " position_ms=" << player.position();
#ifdef Q_OS_WIN
        stream << " ffmpeg_plugin_loaded=" << (GetModuleHandleW(L"ffmpegmediaplugin.dll") != nullptr)
               << " avformat_63_loaded=" << (GetModuleHandleW(L"avformat-63.dll") != nullptr);
#endif
        stream << Qt::endl;
        player.stop();
        app.quit();
    };
    QObject::connect(&buffers, &QAudioBufferOutput::audioBufferReceived, &app, [&](const QAudioBuffer &buffer) {
        if (!buffer.isValid() || buffer.frameCount() <= 0)
            return;
        ++bufferCount;
        frames += buffer.frameCount();
        sampleRate = buffer.format().sampleRate();
        if (bufferCount >= 5 && player.position() >= 500)
            QTimer::singleShot(0, &app, [&] { finish("decoded-and-advanced"); });
    });
    QObject::connect(&player, &QMediaPlayer::errorOccurred, &app, [&] { finish("qt-error"); });
    QTimer::singleShot(17000, &app, [&] { finish("deadline"); });
    QTimer::singleShot(0, &app, [&] { player.setSource(source); player.play(); });
    return app.exec();
}
