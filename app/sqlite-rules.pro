# JNI resolves this class and method by their literal names.
-keep class org.verse.app.SqlitePackService {
    native void extract(int, int);
}
