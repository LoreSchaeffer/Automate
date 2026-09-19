package it.lycoris.automate.script.api;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import it.lycoris.automate.Automate;
import net.fabricmc.loader.api.FabricLoader;
import org.mozilla.javascript.Context;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.Comparator;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.stream.Stream;

/**
 * API for file system operations and data storage within a script's isolated data directory.
 * Provides synchronous and asynchronous methods to read, write, append, delete, and manipulate files and directories.
 */
public class DataStorageApi extends LocalScriptApi {
    private static final Logger LOG = LoggerFactory.getLogger(DataStorageApi.class);
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().setPrettyPrinting().create();
    private static final Path DATA_DIR = Automate.MOD_DIR.resolve("data");
    private final Path scriptDataDir;
    private boolean contextIsolation = true;

    public DataStorageApi(String scriptId) {
        super(scriptId);
        this.scriptDataDir = DATA_DIR.resolve(scriptId);

        if (!Files.exists(scriptDataDir)) {
            try {
                Files.createDirectories(scriptDataDir);
            } catch (Exception e) {
                LOG.error("Failed to create data directory for script '{}': {}", scriptId, e.getMessage(), e);
            }
        }

        Automate.registerConfigObserver(Automate.CONFIG.keys.scriptDataContextIsolation, Boolean.class, newVal -> contextIsolation = newVal);
    }

    /**
     * Reads the entire content of a file as a UTF-8 string.
     *
     * @param relativePath The path to the file relative to the script's data directory.
     * @return The file content as a string.
     * @throws IOException If an I/O error occurs or the file does not exist.
     */
    public String readString(String relativePath) throws IOException {
        Path path = resolveSecurePath(relativePath);
        if (!Files.exists(path) || !Files.isRegularFile(path)) throw new IOException("File does not exist or is not a file: " + path);
        return Files.readString(path, StandardCharsets.UTF_8);
    }

    /**
     * Asynchronously reads the entire content of a file as a UTF-8 string.
     *
     * @param relativePath The path to the file relative to the script's data directory.
     * @param callback     A consumer to receive the file content upon success.
     * @param error        A consumer to handle any exceptions.
     */
    public void readStringAsync(String relativePath, Consumer<String> callback, Consumer<Exception> error) {
        executeAsync(() -> readString(relativePath), callback, error);
    }

    /**
     * Reads the entire content of a file as a byte array.
     *
     * @param relativePath The path to the file relative to the script's data directory.
     * @return The file content as a byte array.
     * @throws IOException If an I/O error occurs or the file does not exist.
     */
    public byte[] readBytes(String relativePath) throws IOException {
        Path path = resolveSecurePath(relativePath);
        if (!Files.exists(path) || !Files.isRegularFile(path)) throw new IOException("File does not exist or is not a file: " + path);
        return Files.readAllBytes(path);
    }

    /**
     * Asynchronously reads the entire content of a file as a byte array.
     *
     * @param relativePath The path to the file relative to the script's data directory.
     * @param callback     A consumer to receive the file content upon success.
     * @param error        A consumer to handle any exceptions.
     */
    public void readBytesAsync(String relativePath, Consumer<byte[]> callback, Consumer<Exception> error) {
        executeAsync(() -> readBytes(relativePath), callback, error);
    }

    /**
     * Reads and deserializes a JSON file into an object of the specified type.
     *
     * @param relativePath The path to the file relative to the script's data directory.
     * @param type         The class of the object to deserialize into.
     * @param <T>          The type of the object.
     * @return The deserialized object.
     * @throws IOException If an I/O error occurs or the file does not exist.
     */
    public <T> T readObject(String relativePath, Class<T> type) throws IOException {
        String json = readString(relativePath);
        return GSON.fromJson(json, type);
    }

    /**
     * Asynchronously reads and deserializes a JSON file into an object of the specified type.
     *
     * @param relativePath The path to the file relative to the script's data directory.
     * @param type         The class of the object to deserialize into.
     * @param callback     A consumer to receive the deserialized object upon success.
     * @param error        A consumer to handle any exceptions.
     */
    public void readObjectAsync(String relativePath, Class<?> type, Consumer<Object> callback, Consumer<Exception> error) {
        executeAsync(() -> readObject(relativePath, type), callback, error);
    }

    /**
     * Writes a UTF-8 string to a file, overwriting it if it exists or creating it if it doesn't.
     * Parent directories are automatically created.
     *
     * @param relativePath The path to the file relative to the script's data directory.
     * @param content      The string content to write.
     * @throws IOException If an I/O error occurs.
     */
    public void writeString(String relativePath, String content) throws IOException {
        Path path = resolveSecurePath(relativePath);
        if (path.getParent() != null && !Files.exists(path.getParent())) Files.createDirectories(path.getParent());

        Files.writeString(path, content, StandardCharsets.UTF_8);
    }

    /**
     * Asynchronously writes a UTF-8 string to a file.
     *
     * @param relativePath The path to the file relative to the script's data directory.
     * @param content      The string content to write.
     * @param callback     A callback to execute upon success (receives null).
     * @param error        A consumer to handle any exceptions.
     */
    public void writeStringAsync(String relativePath, String content, Consumer<Void> callback, Consumer<Exception> error) {
        executeAsync(() -> {
            writeString(relativePath, content);
            return null;
        }, callback, error);
    }

    /**
     * Writes a byte array to a file, overwriting it if it exists or creating it if it doesn't.
     * Parent directories are automatically created.
     *
     * @param relativePath The path to the file relative to the script's data directory.
     * @param content      The byte array content to write.
     * @throws IOException If an I/O error occurs.
     */
    public void writeBytes(String relativePath, byte[] content) throws IOException {
        Path path = resolveSecurePath(relativePath);
        if (path.getParent() != null && !Files.exists(path.getParent())) Files.createDirectories(path.getParent());

        Files.write(path, content);
    }

    /**
     * Asynchronously writes a byte array to a file.
     *
     * @param relativePath The path to the file relative to the script's data directory.
     * @param content      The byte array content to write.
     * @param callback     A callback to execute upon success (receives null).
     * @param error        A consumer to handle any exceptions.
     */
    public void writeBytesAsync(String relativePath, byte[] content, Consumer<Void> callback, Consumer<Exception> error) {
        executeAsync(() -> {
            writeBytes(relativePath, content);
            return null;
        }, callback, error);
    }

    /**
     * Serializes an object to JSON and writes it to a file.
     *
     * @param relativePath The path to the file relative to the script's data directory.
     * @param obj          The object to serialize and write.
     * @throws IOException If an I/O error occurs.
     */
    public void writeObject(String relativePath, Object obj) throws IOException {
        writeString(relativePath, GSON.toJson(obj));
    }

    /**
     * Asynchronously serializes an object to JSON and writes it to a file.
     *
     * @param relativePath The path to the file relative to the script's data directory.
     * @param obj          The object to serialize and write.
     * @param callback     A callback to execute upon success (receives null).
     * @param error        A consumer to handle any exceptions.
     */
    public void writeObjectAsync(String relativePath, Object obj, Consumer<Void> callback, Consumer<Exception> error) {
        executeAsync(() -> {
            writeObject(relativePath, obj);
            return null;
        }, callback, error);
    }

    /**
     * Appends a UTF-8 string to a file, creating it if it doesn't exist.
     * Parent directories are automatically created.
     *
     * @param relativePath The path to the file relative to the script's data directory.
     * @param content      The string content to append.
     * @throws IOException If an I/O error occurs.
     */
    public void appendString(String relativePath, String content) throws IOException {
        Path path = resolveSecurePath(relativePath);
        if (path.getParent() != null && !Files.exists(path.getParent())) Files.createDirectories(path.getParent());

        Files.writeString(path, content, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    }

    /**
     * Asynchronously appends a UTF-8 string to a file.
     *
     * @param relativePath The path to the file relative to the script's data directory.
     * @param content      The string content to append.
     * @param callback     A callback to execute upon success (receives null).
     * @param error        A consumer to handle any exceptions.
     */
    public void appendStringAsync(String relativePath, String content, Consumer<Void> callback, Consumer<Exception> error) {
        executeAsync(() -> {
            appendString(relativePath, content);
            return null;
        }, callback, error);
    }

    /**
     * Appends a byte array to a file, creating it if it doesn't exist.
     * Parent directories are automatically created.
     *
     * @param relativePath The path to the file relative to the script's data directory.
     * @param content      The byte array content to append.
     * @throws IOException If an I/O error occurs.
     */
    public void appendBytes(String relativePath, byte[] content) throws IOException {
        Path path = resolveSecurePath(relativePath);
        if (path.getParent() != null && !Files.exists(path.getParent())) Files.createDirectories(path.getParent());

        Files.write(path, content, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    }

    /**
     * Asynchronously appends a byte array to a file.
     *
     * @param relativePath The path to the file relative to the script's data directory.
     * @param content      The byte array content to append.
     * @param callback     A callback to execute upon success (receives null).
     * @param error        A consumer to handle any exceptions.
     */
    public void appendBytesAsync(String relativePath, byte[] content, Consumer<Void> callback, Consumer<Exception> error) {
        executeAsync(() -> {
            appendBytes(relativePath, content);
            return null;
        }, callback, error);
    }


    /**
     * Creates a directory and any non-existent parent directories.
     *
     * @param path The path of the directory to create.
     * @throws IOException If an I/O error occurs or a file with the same name exists.
     */
    public void mkdir(String path) throws IOException {
        Path resolvedPath = resolveSecurePath(path);
        if (!Files.exists(resolvedPath)) Files.createDirectories(resolvedPath);
        else if (!Files.isDirectory(resolvedPath)) throw new IOException("Path exists but is not a directory: " + resolvedPath);
    }

    /**
     * Asynchronously creates a directory and any non-existent parent directories.
     *
     * @param path     The path of the directory to create.
     * @param callback A callback to execute upon success (receives null).
     * @param error    A consumer to handle any exceptions.
     */
    public void mkdirAsync(String path, Consumer<Void> callback, Consumer<Exception> error) {
        executeAsync(() -> {
            mkdir(path);
            return null;
        }, callback, error);
    }

    /**
     * Checks if a file or directory exists.
     *
     * @param path The path to check.
     * @return true if it exists, false otherwise.
     */
    public boolean exists(String path) {
        try {
            Path resolvedPath = resolveSecurePath(path);
            return Files.exists(resolvedPath);
        } catch (SecurityException e) {
            return false;
        }
    }

    /**
     * Asynchronously checks if a file or directory exists.
     *
     * @param path     The path to check.
     * @param callback A consumer to receive the boolean result.
     */
    public void existsAsync(String path, Consumer<Boolean> callback) {
        executeAsync(() -> exists(path), callback, _ -> callback.accept(false));
    }

    /**
     * Lists the names of files in a directory that match an optional filter.
     *
     * @param path   The path of the directory to list.
     * @param filter An optional predicate to filter the files.
     * @return An array of file names.
     * @throws IOException If an I/O error occurs or the path is not a directory.
     */
    public String[] listFiles(String path, Predicate<Path> filter) throws IOException {
        Path resolvedPath = resolveSecurePath(path);
        if (!Files.exists(resolvedPath) || !Files.isDirectory(resolvedPath)) throw new IOException("Path does not exist or is not a directory: " + resolvedPath);

        try (Stream<Path> stream = Files.list(resolvedPath)) {
            if (filter != null) return stream.filter(filter)
                    .map(p -> p.getFileName().toString())
                    .toArray(String[]::new);
            else return stream.map(p -> p.getFileName().toString())
                    .toArray(String[]::new);
        }
    }

    /**
     * Lists the names of all files in a directory.
     *
     * @param path The path of the directory to list.
     * @return An array of file names.
     * @throws IOException If an I/O error occurs or the path is not a directory.
     */
    public String[] listFiles(String path) throws IOException {
        return listFiles(path, null);
    }

    /**
     * Renames a file to a new name in the same directory.
     *
     * @param currentPath The current path of the file.
     * @param newName     The new name for the file (not a full path).
     * @throws IOException If an I/O error occurs or the target already exists.
     */
    public void rename(String currentPath, String newName) throws IOException {
        Path resolvedOldPath = resolveSecurePath(currentPath);
        if (!Files.exists(resolvedOldPath) || !Files.isRegularFile(resolvedOldPath)) throw new IOException("Source path does not exist or is not a file: " + resolvedOldPath);

        Path newNamePath = Path.of(newName);
        if (newNamePath.getParent() != null) throw new IllegalArgumentException("For renaming, provide only the new file name, not a full path. Use move() to change directories.");

        Path resolvedNewPath = resolvedOldPath.resolveSibling(newName);
        if (Files.exists(resolvedNewPath)) throw new IOException("Target already exists. Cannot rename to: " + resolvedNewPath.getFileName());

        Files.move(resolvedOldPath, resolvedNewPath);
    }

    /**
     * Asynchronously renames a file to a new name in the same directory.
     *
     * @param currentPath The current path of the file.
     * @param newName     The new name for the file (not a full path).
     * @param callback    A callback to execute upon success (receives null).
     * @param error       A consumer to handle any exceptions.
     */
    public void renameAsync(String currentPath, String newName, Consumer<Void> callback, Consumer<Exception> error) {
        executeAsync(() -> {
            rename(currentPath, newName);
            return null;
        }, callback, error);
    }

    /**
     * Moves a file or directory to a new location.
     * Replaces the destination if it already exists. Parent directories are automatically created.
     *
     * @param src  The source path.
     * @param dest The destination path.
     * @throws IOException If an I/O error occurs or the source does not exist.
     */
    public void move(String src, String dest) throws IOException {
        Path resolvedSrc = resolveSecurePath(src);
        if (!Files.exists(resolvedSrc)) throw new IOException("Source path does not exist: " + resolvedSrc);

        Path resolvedDest = resolveSecurePath(dest);


        if (resolvedDest.getParent() != null && !Files.exists(resolvedDest.getParent())) Files.createDirectories(resolvedDest.getParent());

        Files.move(resolvedSrc, resolvedDest, StandardCopyOption.REPLACE_EXISTING);
    }

    /**
     * Asynchronously moves a file or directory to a new location.
     *
     * @param src      The source path.
     * @param dest     The destination path.
     * @param callback A callback to execute upon success (receives null).
     * @param error    A consumer to handle any exceptions.
     */
    public void moveAsync(String src, String dest, Consumer<Void> callback, Consumer<Exception> error) {
        executeAsync(() -> {
            move(src, dest);
            return null;
        }, callback, error);
    }

    /**
     * Copies a file to a new location.
     * Replaces the destination if it already exists. Parent directories are automatically created.
     *
     * @param src  The source path.
     * @param dest The destination path.
     * @throws IOException If an I/O error occurs, source does not exist, or is not a file.
     */
    public void copy(String src, String dest) throws IOException {
        Path resolvedSrc = resolveSecurePath(src);
        if (!Files.exists(resolvedSrc) || !Files.isRegularFile(resolvedSrc)) throw new IOException("Source file does not exist or is not a file: " + resolvedSrc);

        Path resolvedDest = resolveSecurePath(dest);

        if (resolvedDest.getParent() != null && !Files.exists(resolvedDest.getParent())) Files.createDirectories(resolvedDest.getParent());

        Files.copy(resolvedSrc, resolvedDest, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
    }

    /**
     * Asynchronously copies a file to a new location.
     *
     * @param src      The source path.
     * @param dest     The destination path.
     * @param callback A callback to execute upon success (receives null).
     * @param error    A consumer to handle any exceptions.
     */
    public void copyAsync(String src, String dest, Consumer<Void> callback, Consumer<Exception> error) {
        executeAsync(() -> {
            copy(src, dest);
            return null;
        }, callback, error);
    }

    /**
     * Removes a file or directory.
     *
     * @param path      The path to remove.
     * @param recursive true to remove a directory and all its contents recursively.
     * @throws IOException If an I/O error occurs, the path does not exist, or it is a directory and recursive is false.
     */
    public void rm(String path, boolean recursive) throws IOException {
        Path resolvedPath = resolveSecurePath(path);
        if (!Files.exists(resolvedPath)) throw new IOException("Path does not exist: " + resolvedPath);

        if (Files.isDirectory(resolvedPath)) {
            if (recursive) {
                try (Stream<Path> stream = Files.walk(resolvedPath)) {
                    stream.sorted(Comparator.reverseOrder())
                            .forEach(p -> {
                                try {
                                    Files.delete(p);
                                } catch (IOException e) {
                                    throw new RuntimeException("Failed to delete: " + p, e);
                                }
                            });
                }
            } else {
                throw new IOException("Path is a directory. Use recursive option to delete it: " + resolvedPath);
            }
        } else {
            Files.delete(resolvedPath);
        }
    }

    /**
     * Removes a file. Does not remove directories.
     *
     * @param path The path to the file to remove.
     * @throws IOException If an I/O error occurs, the path does not exist, or it is a directory.
     */
    public void rm(String path) throws IOException {
        rm(path, false);
    }

    /**
     * Asynchronously removes a file or directory.
     *
     * @param path      The path to remove.
     * @param recursive true to remove a directory and all its contents recursively.
     * @param callback  A callback to execute upon success (receives null).
     * @param error     A consumer to handle any exceptions.
     */
    public void rmAsync(String path, boolean recursive, Consumer<Void> callback, Consumer<Exception> error) {
        executeAsync(() -> {
            rm(path, recursive);
            return null;
        }, callback, error);
    }

    /**
     * Asynchronously removes a file. Does not remove directories.
     *
     * @param path     The path to the file to remove.
     * @param callback A callback to execute upon success (receives null).
     * @param error    A consumer to handle any exceptions.
     */
    public void rmAsync(String path, Consumer<Void> callback, Consumer<Exception> error) {
        executeAsync(() -> {
            rm(path);
            return null;
        }, callback, error);
    }


    /**
     * Retrieves information about a file or directory.
     *
     * @param path    The path to stat.
     * @param options Link options (e.g., NOFOLLOW_LINKS).
     * @return A FileInfo object containing metadata about the path.
     * @throws IOException If an I/O error occurs or the path does not exist.
     */
    public FileInfo stat(String path, LinkOption... options) throws IOException {
        Path resolvedPath = resolveSecurePath(path);
        if (!Files.exists(resolvedPath, options)) throw new IOException("Path does not exist: " + resolvedPath);

        boolean isDirectory = Files.isDirectory(resolvedPath, options);

        return new FileInfo(
                resolvedPath.getFileName().toString(),
                isDirectory,
                isDirectory ? -1 : Files.size(resolvedPath),
                Files.getLastModifiedTime(resolvedPath, options).toMillis()
        );
    }

    /**
     * Asynchronously retrieves information about a file or directory with specific link options.
     *
     * @param path     The path to stat.
     * @param options  Link options.
     * @param callback A consumer to receive the FileInfo object.
     * @param error    A consumer to handle any exceptions.
     */
    public void statAsync(String path, LinkOption[] options, Consumer<FileInfo> callback, Consumer<Exception> error) {
        executeAsync(() -> stat(path, options), callback, error);
    }

    /**
     * Asynchronously retrieves information about a file or directory.
     *
     * @param path     The path to stat.
     * @param callback A consumer to receive the FileInfo object.
     * @param error    A consumer to handle any exceptions.
     */
    public void statAsync(String path, Consumer<FileInfo> callback, Consumer<Exception> error) {
        executeAsync(() -> stat(path), callback, error);
    }

    /**
     * Creates an InputStream to read from a file.
     *
     * @param path The path to the file.
     * @return An InputStream for reading the file.
     * @throws IOException If an I/O error occurs or the path is not a file.
     */
    public InputStream createReadStream(String path) throws IOException {
        Path resolvedPath = resolveSecurePath(path);
        if (!Files.exists(resolvedPath) || !Files.isRegularFile(resolvedPath)) throw new IOException("File does not exist or is not a file: " + resolvedPath);

        InputStream originalStream = Files.newInputStream(resolvedPath, StandardOpenOption.READ);

        return new FilterInputStream(originalStream) {
            @Override
            public int read() throws IOException {
                int b = super.read();
                if (b == -1) close();
                return b;
            }

            @Override
            public int read(byte[] b, int off, int len) throws IOException {
                int read = super.read(b, off, len);
                if (read == -1) close();
                return read;
            }
        };
    }

    /**
     * Creates an OutputStream to write to a file, truncating it if it exists or creating it if it doesn't.
     *
     * @param path The path to the file.
     * @return An OutputStream for writing to the file.
     * @throws IOException If an I/O error occurs.
     */
    public OutputStream createWriteStream(String path) throws IOException {
        Path resolvedPath = resolveSecurePath(path);
        return Files.newOutputStream(resolvedPath, StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING);
    }


    private Path resolveSecurePath(String relativePath) {
        Path resolvedPath = this.scriptDataDir.resolve(relativePath).normalize();
        Path jailBoundary = this.contextIsolation
                ? this.scriptDataDir
                : FabricLoader.getInstance().getGameDir();

        Path absoluteResolved = resolvedPath.toAbsolutePath();
        Path absoluteJail = jailBoundary.toAbsolutePath();

        if (!absoluteResolved.startsWith(absoluteJail)) throw new SecurityException("Access denied: Path traversal attempt outside allowed boundaries.");

        return absoluteResolved;
    }

    private <T> void executeAsync(Callable<T> task, Consumer<T> onSuccess, Consumer<Exception> onError) {
        CompletableFuture.supplyAsync(() -> {
            try {
                return task.call();
            } catch (Exception e) {
                throw new CompletionException(e);
            }
        }).whenComplete((result, ex) -> Automate.getServer().execute(() -> {
            try (Context _ = Context.enter()) {
                if (ex != null) {
                    if (onError != null) {
                        Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
                        onError.accept((Exception) cause);
                    }
                } else {
                    if (onSuccess != null) onSuccess.accept(result);
                }
            } catch (Exception runtimeEx) {
                Automate.LOG.error("Error executing JS callback: {}", runtimeEx.getMessage(), runtimeEx);
            }
        }));
    }

    public record FileInfo(String name, boolean isDirectory, long size, long lastModifiedTime) {
    }
}
