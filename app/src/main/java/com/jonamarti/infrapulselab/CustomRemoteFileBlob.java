package com.jonamarti.infrapulselab;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;

/** Bounded, process-serial access to the private library. Does not transmit or interpret IR. */
public final class CustomRemoteFileBlob implements CustomRemoteStore.Blob {
    public static final int MAX_BYTES = CustomRemoteLibrary.MAX_BYTES;
    private static final Object PROCESS_LOCK = new Object();

    public interface AtomicAccess {
        /** Stream is owned by the caller. Null means known absence; unreadable is IOException. */
        InputStream openExisting() throws IOException;
        /** Adapter must stage and replace, never truncate the live file. */
        void replace(byte[] bytes) throws IOException;
    }
    private final AtomicAccess access;
    public CustomRemoteFileBlob(AtomicAccess access) { this.access = access; }

    @Override public byte[] read() throws IOException {
        synchronized (PROCESS_LOCK) { return readUnlocked(); }
    }

    private byte[] readUnlocked() throws IOException {
        try (InputStream source = access.openExisting()) {
            if (source == null) return null;
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            byte[] chunk = new byte[4096];
            while (true) {
                int n = source.read(chunk, 0, Math.min(chunk.length, MAX_BYTES + 1 - bytes.size()));
                if (n < 0) return bytes.toByteArray();
                if (n == 0 || bytes.size() + n > MAX_BYTES)
                    throw new IOException("Tamaño de biblioteca no válido");
                bytes.write(chunk, 0, n);
            }
        }
    }

    @Override public CustomRemoteStore.WriteResult compareAndSet(byte[] expected, byte[] replacement) throws IOException {
        if (replacement == null || replacement.length > MAX_BYTES)
            throw new IOException("Tamaño de biblioteca no válido");
        synchronized (PROCESS_LOCK) {
            if (!Arrays.equals(expected, readUnlocked())) return CustomRemoteStore.WriteResult.CONFLICT;
            access.replace(replacement);
            // Android's finishWrite does not return a success flag. Read back before reporting SAVED.
            if (!Arrays.equals(replacement, readUnlocked())) throw new IOException("No se pudo confirmar la biblioteca");
            return CustomRemoteStore.WriteResult.SAVED;
        }
    }
}
