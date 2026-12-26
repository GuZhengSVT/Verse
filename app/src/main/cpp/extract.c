#include <jni.h>
#include <sqlite3.h>
#include <arpa/inet.h>
#include <errno.h>
#include <stdint.h>
#include <string.h>
#include <sys/stat.h>
#include <unistd.h>

#define MIB (1024 * 1024)
#define MAX_BYTES (64 * MIB)
#define CHUNK 65536

static int transfer(int fd, void *buf, size_t n, int output) {
    unsigned char *p = buf;
    while (n) {
        ssize_t k = output ? write(fd, p, n) : read(fd, p, n);
        if (k < 0 && errno == EINTR) continue;
        if (k <= 0) return 0;
        p += k;
        n -= k;
    }
    return 1;
}

static int budget(void *state) {
    return --*(int *)state <= 0;
}

static int option(sqlite3 *db, int op, int value) {
    int actual = -1;
    return sqlite3_db_config(db, op, value, &actual) == SQLITE_OK && actual == value;
}

// No SQL supplied by the file is ever passed to a prepare/exec call.
static int exact(sqlite3 *db, const char *sql, const char **expected, int count) {
    sqlite3_stmt *st = NULL;
    int ok = sqlite3_prepare_v2(db, sql, -1, &st, NULL) == SQLITE_OK;
    for (int i = 0; ok && i < count; i++) {
        ok = sqlite3_step(st) == SQLITE_ROW && sqlite3_column_type(st, 0) == SQLITE_TEXT;
        if (!ok) break;
        const unsigned char *text = sqlite3_column_text(st, 0);
        size_t length = strlen(expected[i]);
        ok = text && sqlite3_column_bytes(st, 0) == (int)length && !memcmp(text, expected[i], length);
    }
    ok = ok && sqlite3_step(st) == SQLITE_DONE;
    return sqlite3_finalize(st) == SQLITE_OK && ok;
}

static int authorize(void *unused, int op, const char *table, const char *column,
                     const char *schema, const char *source) {
    if (source) return SQLITE_DENY;
    if (op == SQLITE_SELECT) return SQLITE_OK;
    if (op == SQLITE_READ && schema && !strcmp(schema, "main") && table && column &&
        (!strcmp(table, "manifest") || !strcmp(table, "poems") || !strcmp(table, "translations")) &&
        (!strcmp(column, "seq") || !strcmp(column, "data"))) return SQLITE_OK;
    return SQLITE_DENY;
}

static int emit_table(sqlite3 *db, int fd, unsigned type, const char *sql, int *remaining) {
    sqlite3_stmt *st = NULL;
    if (sqlite3_prepare_v3(db, sql, -1, SQLITE_PREPARE_NO_VTAB, &st, NULL) != SQLITE_OK) return 0;
    int seq = 0, previous = CHUNK, rc;
    while ((rc = sqlite3_step(st)) == SQLITE_ROW) {
        if (previous != CHUNK || (type == 1 && seq) ||
            sqlite3_column_type(st, 0) != SQLITE_INTEGER || sqlite3_column_int64(st, 0) != ++seq ||
            sqlite3_column_type(st, 1) != SQLITE_BLOB) break;
        int n = sqlite3_column_bytes(st, 1);
        const void *blob = sqlite3_column_blob(st, 1);
        if (!blob || n < 1 || n > CHUNK || n > *remaining) break;
        uint32_t header = htonl((type << 24) | (unsigned)n);
        if (!transfer(fd, &header, sizeof(header), 1) || !transfer(fd, (void *)blob, n, 1)) break;
        previous = n;
        *remaining -= n;
    }
    return sqlite3_finalize(st) == SQLITE_OK && rc == SQLITE_DONE && (seq || type == 3);
}

static int extract(sqlite3 *db, int fd) {
    int ticks = 100000;
    sqlite3_progress_handler(db, 1000, budget, &ticks);
    sqlite3_limit(db, SQLITE_LIMIT_LENGTH, CHUNK + 1024);
    sqlite3_limit(db, SQLITE_LIMIT_SQL_LENGTH, 4096);
    sqlite3_limit(db, SQLITE_LIMIT_COLUMN, 16);
    sqlite3_limit(db, SQLITE_LIMIT_EXPR_DEPTH, 24);
    sqlite3_limit(db, SQLITE_LIMIT_ATTACHED, 0);
    sqlite3_limit(db, SQLITE_LIMIT_VDBE_OP, 20000);
    const char *ok[] = {"ok"};
    const char *ddl[] = {
        "CREATE TABLE manifest(seq INTEGER PRIMARY KEY, data BLOB NOT NULL)",
        "CREATE TABLE poems(seq INTEGER PRIMARY KEY, data BLOB NOT NULL)",
        "CREATE TABLE translations(seq INTEGER PRIMARY KEY, data BLOB NOT NULL)"
    };
    int remaining = MAX_BYTES;
    int valid = option(db, SQLITE_DBCONFIG_DEFENSIVE, 1) &&
        option(db, SQLITE_DBCONFIG_TRUSTED_SCHEMA, 0) &&
        option(db, SQLITE_DBCONFIG_ENABLE_TRIGGER, 0) &&
        option(db, SQLITE_DBCONFIG_ENABLE_VIEW, 0) &&
        sqlite3_exec(db, "PRAGMA cell_size_check=ON; PRAGMA query_only=ON;", NULL, NULL, NULL) == SQLITE_OK &&
        exact(db, "PRAGMA integrity_check(1)", ok, 1) &&
        exact(db, "SELECT sql FROM main.sqlite_schema ORDER BY name", ddl, 3) &&
        sqlite3_set_authorizer(db, authorize, NULL) == SQLITE_OK &&
        emit_table(db, fd, 1, "SELECT seq,data FROM main.manifest ORDER BY seq", &remaining) &&
        emit_table(db, fd, 2, "SELECT seq,data FROM main.poems ORDER BY seq", &remaining) &&
        emit_table(db, fd, 3, "SELECT seq,data FROM main.translations ORDER BY seq", &remaining);
    sqlite3_progress_handler(db, 0, NULL, NULL);
    return valid;
}

JNIEXPORT void JNICALL
Java_org_verse_app_SqlitePackService_extract(JNIEnv *env, jobject self, jint in, jint out) {
    struct stat st;
    if (fstat(in, &st) || !S_ISREG(st.st_mode) || st.st_size < 512 || st.st_size > MAX_BYTES) return;
    if (sqlite3_initialize() != SQLITE_OK) return;
    sqlite3_hard_heap_limit64(96 * MIB);
    unsigned char *bytes = sqlite3_malloc64(st.st_size);
    sqlite3 *db = NULL;
    int success = bytes && transfer(in, bytes, st.st_size, 0) &&
        !memcmp(bytes, "SQLite format 3", 16) && bytes[18] == 1 && bytes[19] == 1 &&
        sqlite3_open_v2(":memory:", &db, SQLITE_OPEN_READWRITE | SQLITE_OPEN_CREATE | SQLITE_OPEN_MEMORY, NULL) == SQLITE_OK &&
        sqlite3_deserialize(db, "main", bytes, st.st_size, st.st_size, SQLITE_DESERIALIZE_READONLY) == SQLITE_OK &&
        extract(db, out);
    if (db && sqlite3_close(db) != SQLITE_OK) return;
    sqlite3_free(bytes);
    uint32_t end = 0;
    if (success) transfer(out, &end, sizeof(end), 1);
}
