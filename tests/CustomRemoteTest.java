import com.jonamarti.infrapulselab.CustomRemoteLibrary;
import com.jonamarti.infrapulselab.IrSignal;
import java.util.Arrays;

public final class CustomRemoteTest {
    private static void check(boolean ok) {
        if (!ok) throw new AssertionError("Custom remote fixture failed");
    }
    private static void reject(Runnable step) {
        try { step.run(); } catch (IllegalArgumentException ex) { return; }
        throw new AssertionError("Expected validation rejection");
    }
    public static void main(String[] args) {
        CustomRemoteLibrary empty = new CustomRemoteLibrary();
        CustomRemoteLibrary one = empty.addRemote("Lámpara ficticia", 2);
        check(empty.remotes.isEmpty());
        CustomRemoteLibrary.Remote a = one.remotes.get(0);
        check(a.buttons.get(0).name.equals("Botón 1") && a.buttons.get(1).name.equals("Botón 2"));
        long first = a.buttons.get(0).id;
        long second = a.buttons.get(1).id;
        check(first != second && a.buttons.get(0).signal == null);
        int[] sample = {125, 250, 375}; // purely synthetic; no transmitter exists in this test
        CustomRemoteLibrary edited = one.renameRemote(a.id, "Luz ficticia")
                .renameButton(a.id, second, "Nivel")
                .assign(a.id, second, new IrSignal(38000, sample, "A|B"));
        sample[0] = 900;
        check(one.remotes.get(0).buttons.get(1).signal == null);
        byte[] bytes = edited.encode();
        CustomRemoteLibrary restored = CustomRemoteLibrary.decode(bytes);
        check(Arrays.equals(bytes, restored.encode()));
        CustomRemoteLibrary.Remote r = restored.remotes.get(0);
        check(r.name.equals("Luz ficticia") && r.id == a.id);
        check(r.buttons.get(0).id == first && r.buttons.get(1).id == second);
        check(r.buttons.get(1).name.equals("Nivel"));
        IrSignal saved = r.buttons.get(1).signal;
        check(saved.label.equals("A|B") && saved.hz == 38000 && saved.pattern()[0] == 125);
        check(restored.addRemote("Segunda", 1).remotes.get(1).id > second);
        check(restored.assign(a.id, second, null).remotes.get(0).buttons.get(1).signal == null);
        reject(() -> restored.renameButton(a.id, 999, "No existe"));
        reject(() -> restored.addRemote(" ", 1));
        reject(() -> restored.addRemote("Fuera de límite", 999));
        reject(() -> CustomRemoteLibrary.decode(Arrays.copyOf(bytes, bytes.length - 1)));
        reject(() -> CustomRemoteLibrary.decode(Arrays.copyOf(bytes, bytes.length + 1)));
        check(Arrays.equals(bytes, restored.encode()));
        System.out.println("Custom remotes: immutable edits, IDs, synthetic signal, round trip and rejection PASS");
    }
}
