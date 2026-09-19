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

    public String readString(String relativePath) throws IOException {
        Path path = resolveSecurePath(relativePath);
        if (!Files.exists(path) || !Files.isRegularFile(path)) throw new IOException("File does not exist or is not a file: " + path);
        return Files.readString(path, StandardCharsets.UTF_8);
    }

    public void readStringAsync(String relativePath, Consumer<String> callback, Consumer<Exception> error) {
        executeAsync(() -> readString(relativePath), callback, error);
    }

    public byte[] readBytes(String relativePath) throws IOException {
        Path path = resolveSecurePath(relativePath);
        if (!Files.exists(path) || !Files.isRegularFile(path)) throw new IOException("File does not exist or is not a file: " + path);
        return Files.readAllBytes(path);
    }

    public void readBytesAsync(String relativePath, Consumer<byte[]> callback, Consumer<Exception> error) {
        executeAsync(() -> readBytes(relativePath), callback, error);
    }

    public <T> T readObject(String relativePath, Class<T> type) throws IOException {
        String json = readString(relativePath);
        return GSON.fromJson(json, type);
    }

    public void readObjectAsync(String relativePath, Class<?> type, Consumer<Object> callback, Consumer<Exception> error) {
        executeAsync(() -> readObject(relativePath, type), callback, error);
    }

    public void writeString(String relativePath, String content) throws IOException {
        Path path = resolveSecurePath(relativePath);
        if (path.getParent() != null && !Files.exists(path.getParent())) Files.createDirectories(path.getParent());

        Files.writeString(path, content, StandardCharsets.UTF_8);
    }

    public void writeStringAsync(String relativePath, String content, Consumer<Void> callback, Consumer<Exception> error) {
        executeAsync(() -> {
            writeString(relativePath, content);
            return null;
        }, callback, error);
    }

    public void writeBytes(String relativePath, byte[] content) throws IOException {
        Path path = resolveSecurePath(relativePath);
        if (path.getParent() != null && !Files.exists(path.getParent())) Files.createDirectories(path.getParent());

        Files.write(path, content);
    }

    public void writeBytesAsync(String relativePath, byte[] content, Consumer<Void> callback, Consumer<Exception> error) {
        executeAsync(() -> {
            writeBytes(relativePath, content);
            return null;
        }, callback, error);
    }

    public void writeObject(String relativePath, Object obj) throws IOException {
        writeString(relativePath, GSON.toJson(obj));
    }

    public void writeObjectAsync(String relativePath, Object obj, Consumer<Void> callback, Consumer<Exception> error) {
        executeAsync(() -> {
            writeObject(relativePath, obj);
            return null;
        }, callback, error);
    }

    public void appendString(String relativePath, String content) throws IOException {
        Path path = resolveSecurePath(relativePath);
        if (path.getParent() != null && !Files.exists(path.getParent())) Files.createDirectories(path.getParent());

        Files.writeString(path, content, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    }

    public void appendStringAsync(String relativePath, String content, Consumer<Void> callback, Consumer<Exception> error) {
        executeAsync(() -> {
            appendString(relativePath, content);
            return null;
        }, callback, error);
    }

    public void appendBytes(String relativePath, byte[] content) throws IOException {
        Path path = resolveSecurePath(relativePath);
        if (path.getParent() != null && !Files.exists(path.getParent())) Files.createDirectories(path.getParent());

        Files.write(path, content, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    }

    public void appendBytesAsync(String relativePath, byte[] content, Consumer<Void> callback, Consumer<Exception> error) {
        executeAsync(() -> {
            appendBytes(relativePath, content);
            return null;
        }, callback, error);
    }


    public void mkdir(String path) throws IOException {
        Path resolvedPath = resolveSecurePath(path);
        if (!Files.exists(resolvedPath)) Files.createDirectories(resolvedPath);
        else if (!Files.isDirectory(resolvedPath)) throw new IOException("Path exists but is not a directory: " + resolvedPath);
    }

    public void mkdirAsync(String path, Consumer<Void> callback, Consumer<Exception> error) {
        executeAsync(() -> {
            mkdir(path);
            return null;
        }, callback, error);
    }

    public boolean exists(String path) {
        try {
            Path resolvedPath = resolveSecurePath(path);
            return Files.exists(resolvedPath);
        } catch (SecurityException e) {
            return false;
        }
    }

    public void existsAsync(String path, Consumer<Boolean> callback) {
        executeAsync(() -> exists(path), callback, _ -> callback.accept(false));
    }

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

    public String[] listFiles(String path) throws IOException {
        return listFiles(path, null);
    }

    public void rename(String currentPath, String newName) throws IOException {
        Path resolvedOldPath = resolveSecurePath(currentPath);
        if (!Files.exists(resolvedOldPath) || !Files.isRegularFile(resolvedOldPath)) throw new IOException("Source path does not exist or is not a file: " + resolvedOldPath);

        Path newNamePath = Path.of(newName);
        if (newNamePath.getParent() != null) throw new IllegalArgumentException("For renaming, provide only the new file name, not a full path. Use move() to change directories.");

        Path resolvedNewPath = resolvedOldPath.resolveSibling(newName);
        if (Files.exists(resolvedNewPath)) throw new IOException("Target already exists. Cannot rename to: " + resolvedNewPath.getFileName());

        Files.move(resolvedOldPath, resolvedNewPath);
    }

    public void renameAsync(String currentPath, String newName, Consumer<Void> callback, Consumer<Exception> error) {
        executeAsync(() -> {
            rename(currentPath, newName);
            return null;
        }, callback, error);
    }

    public void move(String src, String dest) throws IOException {
        Path resolvedSrc = resolveSecurePath(src);
        if (!Files.exists(resolvedSrc)) throw new IOException("Source path does not exist: " + resolvedSrc);

        Path resolvedDest = resolveSecurePath(dest);


        if (resolvedDest.getParent() != null && !Files.exists(resolvedDest.getParent())) Files.createDirectories(resolvedDest.getParent());

        Files.move(resolvedSrc, resolvedDest, StandardCopyOption.REPLACE_EXISTING);
    }

    public void moveAsync(String src, String dest, Consumer<Void> callback, Consumer<Exception> error) {
        executeAsync(() -> {
            move(src, dest);
            return null;
        }, callback, error);
    }

    public void copy(String src, String dest) throws IOException {
        Path resolvedSrc = resolveSecurePath(src);
        if (!Files.exists(resolvedSrc) || !Files.isRegularFile(resolvedSrc)) throw new IOException("Source file does not exist or is not a file: " + resolvedSrc);

        Path resolvedDest = resolveSecurePath(dest);

        if (resolvedDest.getParent() != null && !Files.exists(resolvedDest.getParent())) Files.createDirectories(resolvedDest.getParent());

        Files.copy(resolvedSrc, resolvedDest, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
    }

    public void copyAsync(String src, String dest, Consumer<Void> callback, Consumer<Exception> error) {
        executeAsync(() -> {
            copy(src, dest);
            return null;
        }, callback, error);
    }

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

    public void rm(String path) throws IOException {
        rm(path, false);
    }

    public void rmAsync(String path, boolean recursive, Consumer<Void> callback, Consumer<Exception> error) {
        executeAsync(() -> {
            rm(path, recursive);
            return null;
        }, callback, error);
    }

    public void rmAsync(String path, Consumer<Void> callback, Consumer<Exception> error) {
        executeAsync(() -> {
            rm(path);
            return null;
        }, callback, error);
    }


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

    public void statAsync(String path, LinkOption[] options, Consumer<FileInfo> callback, Consumer<Exception> error) {
        executeAsync(() -> stat(path, options), callback, error);
    }

    public void statAsync(String path, Consumer<FileInfo> callback, Consumer<Exception> error) {
        executeAsync(() -> stat(path), callback, error);
    }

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
