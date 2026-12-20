// Fixed app-owned managed file operations. No shell, external program or overwrite.
#define _GNU_SOURCE
#include <jni.h>
#include <errno.h>
#include <fcntl.h>
#include <stdint.h>
#include <string.h>
#include <sys/stat.h>
#include <sys/syscall.h>
#include <unistd.h>

enum { OK, COLLISION, UNAVAILABLE, UNSAFE, FAILED };
enum { PATH_LIMIT = 4096 };

static int bytes(JNIEnv *env, jbyteArray input, char out[PATH_LIMIT]) {
    if (!input) return 0;
    jsize len = (*env)->GetArrayLength(env, input);
    if (len <= 0 || len >= PATH_LIMIT) return 0;
    (*env)->GetByteArrayRegion(env, input, 0, len, (jbyte *)out);
    if ((*env)->ExceptionCheck(env) || memchr(out, '\0', (size_t)len)) return 0;
    out[len] = '\0';
    return 1;
}

static int allowed_part(const char *part) {
    if (!*part || part[0] == '.' || strlen(part) > 255) return 0;
    for (const unsigned char *p = (const unsigned char *)part; *p; ++p)
        if (*p < 32 || *p == 127 || *p == ':' || *p == '\\') return 0;
    return 1;
}

// Resolve every directory relative to an already-open confined descriptor.
static int open_parent(int root, char *relative, char **leaf) {
    int parent = dup(root);
    if (parent < 0) return -1;
    char *part = relative;
    for (;;) {
        char *slash = strchr(part, '/');
        if (slash) *slash = '\0';
        if (!allowed_part(part)) {
            close(parent);
            errno = EINVAL;
            return -1;
        }
        if (!slash) {
            *leaf = part;
            return parent;
        }
        int next = openat(parent, part, O_PATH | O_DIRECTORY | O_NOFOLLOW | O_CLOEXEC);
        close(parent);
        if (next < 0) return -1;
        parent = next;
        part = slash + 1;
    }
}

static int classify(int code) {
    switch (code) {
        case EEXIST: case ENOTEMPTY: return COLLISION;
        case ENOSYS: case EOPNOTSUPP: case EXDEV: return UNAVAILABLE;
        case ELOOP: case ENOTDIR: case ENOENT: case EINVAL: return UNSAFE;
        default: return FAILED;
    }
}

static int matching(const struct stat *st, const jlong pair[2]) {
    return (uint64_t)st->st_dev == (uint64_t)pair[0] &&
           (uint64_t)st->st_ino == (uint64_t)pair[1];
}

static int matching_dir(int fd, const jlong pair[2]) {
    struct stat st;
    return fstat(fd, &st) == 0 && S_ISDIR(st.st_mode) && matching(&st, pair);
}

JNIEXPORT jint JNICALL
Java_com_orqen_harness_runtime_ManagedWorkspaceNative_mutateNative(
    JNIEnv *env, jclass type, jbyteArray abs_root, jbyteArray src, jbyteArray dst, jboolean directory,
    jlongArray ids)
{
    (void)type;
    char root[PATH_LIMIT], source[PATH_LIMIT], target[PATH_LIMIT];
    if (!bytes(env, abs_root, root) || root[0] != '/' || !bytes(env, dst, target) ||
        (src && !bytes(env, src, source))) return UNSAFE;
    if (!ids || (*env)->GetArrayLength(env, ids) != 8) return UNSAFE;
    jlong expected[8];
    (*env)->GetLongArrayRegion(env, ids, 0, 8, expected);
    if ((*env)->ExceptionCheck(env)) return UNSAFE;
    int root_fd = open(root, O_PATH | O_DIRECTORY | O_NOFOLLOW | O_CLOEXEC);
    if (root_fd < 0) return classify(errno);
    if (!matching_dir(root_fd, expected)) {
        close(root_fd);
        return UNSAFE;
    }
    char *target_name, *source_name;
    int target_fd = open_parent(root_fd, target, &target_name);
    if (target_fd < 0) {
        int result = classify(errno);
        close(root_fd);
        return result;
    }
    int result;
    if (!matching_dir(target_fd, expected + 2)) {
        result = UNSAFE;
    } else if (!src) {
        result = mkdirat(target_fd, target_name, 0777) == 0 ? OK : classify(errno);
    } else {
        int source_fd = open_parent(root_fd, source, &source_name);
        if (source_fd < 0) {
            result = classify(errno);
        } else {
            struct stat st;
            if (!matching_dir(source_fd, expected + 4))
                result = UNSAFE;
            else if (fstatat(source_fd, source_name, &st, AT_SYMLINK_NOFOLLOW) != 0)
                result = classify(errno);
            else if (!matching(&st, expected + 6) ||
                     (directory ? !S_ISDIR(st.st_mode) : !S_ISREG(st.st_mode)))
                result = UNSAFE;
            else {
#if defined(SYS_renameat2)
                const unsigned rename_noreplace = 1;
                int moved = syscall(SYS_renameat2, source_fd, source_name, target_fd, target_name, rename_noreplace);
                // Older filesystems can report EINVAL for an unsupported rename flag.
                result = moved == 0 ? OK : errno == EINVAL ? UNAVAILABLE : classify(errno);
#else
                result = UNAVAILABLE;
#endif
            }
            close(source_fd);
        }
    }
    close(target_fd);
    close(root_fd);
    return result;
}
