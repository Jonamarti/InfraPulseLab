package com.jonamarti.infrapulselab;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Versioned data model only: no Android, transmitter, scanner, or side effects. */
public final class CustomRemoteLibrary {
    private static final int MAGIC = 0x4952504c;
    private static final int VERSION = 1;
    private static final int MAX_REMOTES = 12, MAX_BUTTONS = 16, MAX_PULSES = 20000;
    static final int MAX_BYTES = 1024 * 1024;
    private final long nextId;
    public final List<Remote> remotes;

    public static final class Remote {
        public final long id;
        public final String name;
        public final List<Button> buttons;
        private Remote(long id, String name, List<Button> buttons) {
            this.id = id;
            this.name = validName(name);
            this.buttons = Collections.unmodifiableList(new ArrayList<>(buttons));
        }
    }

    public static final class Button {
        public final long id;
        public final String name;
        public final IrSignal signal; // null until explicitly assigned
        private Button(long id, String name, IrSignal signal) {
            this.id = id;
            this.name = validName(name);
            this.signal = signal;
        }
    }

    public CustomRemoteLibrary() { this(1, Collections.emptyList()); }

    private CustomRemoteLibrary(long nextId, List<Remote> remotes) {
        this.nextId = nextId;
        this.remotes = Collections.unmodifiableList(new ArrayList<>(remotes));
    }

    private static void require(boolean valid, String message) {
        if (!valid) throw new IllegalArgumentException(message);
    }

    private static String validName(String name) {
        require(name != null && !name.trim().isEmpty() && name.length() <= 80,
                "Indica un nombre de hasta 80 caracteres");
        return name;
    }

    public CustomRemoteLibrary addRemote(String name, int count) {
        require(remotes.size() < MAX_REMOTES && count >= 1 && count <= MAX_BUTTONS, "Límite de mandos o botones");
        require(nextId <= Long.MAX_VALUE - count - 1, "No quedan identificadores");
        List<Button> buttons = new ArrayList<>();
        long id = nextId + 1;
        for (int i = 1; i <= count; i++) buttons.add(new Button(id++, "Botón " + i, null));
        List<Remote> draft = new ArrayList<>(remotes);
        draft.add(new Remote(nextId, name, buttons));
        return checkedDraft(id, draft);
    }

    public CustomRemoteLibrary renameRemote(long remoteId, String name) {
        Remote r = remotes.get(remoteIndex(remoteId));
        return replace(r, new Remote(r.id, name, r.buttons));
    }

    public CustomRemoteLibrary renameButton(long remoteId, long buttonId, String name) {
        return updateButton(remoteId, buttonId, name, null, false);
    }

    public CustomRemoteLibrary assign(long remoteId, long buttonId, IrSignal signal) {
        return updateButton(remoteId, buttonId, null, signal, true);
    }

    private CustomRemoteLibrary updateButton(long remoteId, long buttonId, String name, IrSignal signal,
                                             boolean replacingSignal) {
        Remote r = remotes.get(remoteIndex(remoteId));
        List<Button> buttons = new ArrayList<>(r.buttons);
        for (int i = 0; i < buttons.size(); i++) {
            Button b = buttons.get(i);
            if (b.id != buttonId) continue;
            buttons.set(i, replacingSignal ? new Button(b.id, b.name, signal) : new Button(b.id, name, b.signal));
            return replace(r, new Remote(r.id, r.name, buttons));
        }
        throw new IllegalArgumentException("Botón inexistente en este mando");
    }

    private int remoteIndex(long id) {
        for (int i = 0; i < remotes.size(); i++) if (remotes.get(i).id == id) return i;
        throw new IllegalArgumentException("Mando inexistente");
    }

    private CustomRemoteLibrary replace(Remote before, Remote after) {
        List<Remote> draft = new ArrayList<>(remotes);
        draft.set(remoteIndex(before.id), after);
        return checkedDraft(nextId, draft);
    }

    private static CustomRemoteLibrary checkedDraft(long nextId, List<Remote> remotes) {
        CustomRemoteLibrary draft = new CustomRemoteLibrary(nextId, remotes);
        draft.encode(); // reject a draft that could not be saved; original is unchanged.
        return draft;
    }

    public byte[] encode() {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            out.writeInt(MAGIC); out.writeInt(VERSION); out.writeLong(nextId); out.writeInt(remotes.size());
            for (Remote r : remotes) {
                out.writeLong(r.id); out.writeUTF(r.name); out.writeInt(r.buttons.size());
                for (Button b : r.buttons) {
                    out.writeLong(b.id); out.writeUTF(b.name); out.writeByte(b.signal == null ? 0 : 1);
                    if (b.signal != null) {
                        int[] pulses = b.signal.pattern();
                        require(pulses.length <= MAX_PULSES && b.signal.label.length() <= 120, "Señal demasiado grande");
                        out.writeInt(b.signal.hz); out.writeUTF(b.signal.label); out.writeInt(pulses.length);
                        for (int pulse : pulses) out.writeInt(pulse);
                    }
                    require(bytes.size() <= MAX_BYTES, "Biblioteca demasiado grande");
                }
            }
        } catch (IOException e) {
            throw new IllegalArgumentException("No se pudo guardar la biblioteca", e);
        }
        return bytes.toByteArray();
    }

    public static CustomRemoteLibrary decode(byte[] bytes) {
        require(bytes != null && bytes.length <= MAX_BYTES, "Biblioteca demasiado grande o inexistente");
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes))) {
            require(in.readInt() == MAGIC && in.readInt() == VERSION, "Formato de biblioteca no admitido");
            long next = in.readLong();
            require(next > 0, "Secuencia inválida");
            Set<Long> ids = new HashSet<>();
            int count = in.readInt();
            require(count >= 0 && count <= MAX_REMOTES, "Número de mandos inválido");
            List<Remote> remotes = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                long remoteId = readId(in, next, ids);
                String name = in.readUTF();
                int buttonsCount = in.readInt();
                require(buttonsCount >= 1 && buttonsCount <= MAX_BUTTONS, "Número de botones inválido");
                List<Button> buttons = new ArrayList<>();
                for (int j = 0; j < buttonsCount; j++) {
                    long id = readId(in, next, ids);
                    String buttonName = in.readUTF();
                    int assigned = in.readUnsignedByte();
                    require(assigned == 0 || assigned == 1, "Asignación inválida");
                    IrSignal signal = null;
                    if (assigned == 1) {
                        int hz = in.readInt();
                        String label = in.readUTF();
                        int length = in.readInt();
                        require(label.length() <= 120 && length >= 1 && length <= MAX_PULSES
                                && length <= in.available() / Integer.BYTES, "Señal inválida");
                        int[] pulses = new int[length];
                        for (int k = 0; k < length; k++) pulses[k] = in.readInt();
                        signal = new IrSignal(hz, pulses, label);
                    }
                    buttons.add(new Button(id, buttonName, signal));
                }
                remotes.add(new Remote(remoteId, name, buttons));
            }
            require(in.read() == -1, "Hay datos sobrantes en la biblioteca");
            return new CustomRemoteLibrary(next, remotes);
        } catch (IOException e) {
            throw new IllegalArgumentException("Biblioteca incompleta o inválida", e);
        }
    }

    private static long readId(DataInputStream in, long next, Set<Long> ids) throws IOException {
        long id = in.readLong();
        require(id > 0 && id < next && ids.add(id), "Identificador repetido o inválido");
        return id;
    }
}
