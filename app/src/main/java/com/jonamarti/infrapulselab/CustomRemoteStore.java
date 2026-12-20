package com.jonamarti.infrapulselab;

import java.io.IOException;

/** The Android adapter must use a separate, atomically replaced file. No transmitter belongs here. */
public final class CustomRemoteStore {
    public enum LoadStatus { NEW, READY, INVALID, IO_ERROR }
    public enum SaveStatus { SAVED, STALE, RELOAD_REQUIRED, IO_ERROR }
    public enum WriteResult { SAVED, CONFLICT }

    public interface Blob {
        /** Null is only for a genuinely absent snapshot, not an unreadable one. */
        byte[] read() throws IOException;
        /** Atomically compare current bytes (null means absent) and commit or leave the old value intact. */
        WriteResult compareAndSet(byte[] expected, byte[] replacement) throws IOException;
    }

    public static final class State {
        public final CustomRemoteLibrary library;
        public final LoadStatus status;
        private final CustomRemoteStore owner;
        private final byte[] original;

        private State(CustomRemoteStore owner, CustomRemoteLibrary library, LoadStatus status, byte[] original) {
            this.owner = owner;
            this.library = library;
            this.status = status;
            this.original = copy(original);
        }
    }

    private final Blob blob;

    public CustomRemoteStore(Blob blob) {
        if (blob == null) throw new IllegalArgumentException("Falta almacenamiento para mandos");
        this.blob = blob;
    }

    public State load() {
        try {
            byte[] content = blob.read();
            if (content == null) return new State(this, new CustomRemoteLibrary(), LoadStatus.NEW, null);
            return new State(this, CustomRemoteLibrary.decode(content), LoadStatus.READY, content);
        } catch (IllegalArgumentException ex) {
            return new State(this, null, LoadStatus.INVALID, null);
        } catch (IOException ex) {
            return new State(this, null, LoadStatus.IO_ERROR, null);
        }
    }

    public SaveStatus save(State expected, CustomRemoteLibrary replacement) {
        if (expected == null || expected.owner != this || expected.library == null)
            return SaveStatus.RELOAD_REQUIRED;
        if (replacement == null) throw new IllegalArgumentException("Falta biblioteca candidata");
        try {
            WriteResult result = blob.compareAndSet(copy(expected.original), replacement.encode());
            return result == WriteResult.SAVED ? SaveStatus.SAVED :
                    result == WriteResult.CONFLICT ? SaveStatus.STALE : SaveStatus.IO_ERROR;
        } catch (IOException ex) {
            return SaveStatus.IO_ERROR;
        }
    }

    private static byte[] copy(byte[] data) { return data == null ? null : data.clone(); }
}
