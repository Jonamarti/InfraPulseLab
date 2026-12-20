import com.jonamarti.infrapulselab.CustomRemoteLibrary;
import com.jonamarti.infrapulselab.CustomRemoteStore;
import java.io.IOException;
import java.util.Arrays;

public final class CustomRemoteStoreTest {
    private static final class Fake implements CustomRemoteStore.Blob {
        byte[] bytes;
        int writes;
        boolean fail, failRead;
        public byte[] read() throws IOException {
            if (failRead) throw new IOException("read");
            return bytes == null ? null : bytes.clone();
        }
        public CustomRemoteStore.WriteResult compareAndSet(byte[] expected, byte[] result) throws IOException {
            if (!Arrays.equals(expected, bytes)) return CustomRemoteStore.WriteResult.CONFLICT;
            if (fail) throw new IOException("write");
            bytes = result.clone(); writes++;
            return CustomRemoteStore.WriteResult.SAVED;
        }
    }

    private static void check(boolean ok) {
        if (!ok) throw new AssertionError("Custom remote store fixture failed");
    }

    public static void main(String[] args) {
        Fake backing = new Fake();
        CustomRemoteStore store = new CustomRemoteStore(backing);
        CustomRemoteStore.State original = store.load();
        check(original.status == CustomRemoteStore.LoadStatus.NEW && backing.writes == 0);
        CustomRemoteLibrary first = original.library.addRemote("Luz de ensayo", 2);
        backing.fail = true;
        check(store.save(original, first) == CustomRemoteStore.SaveStatus.IO_ERROR);
        check(backing.bytes == null && backing.writes == 0);
        backing.fail = false;
        check(store.save(original, first) == CustomRemoteStore.SaveStatus.SAVED);
        check(store.save(original, original.library.addRemote("Otra edición", 1)) == CustomRemoteStore.SaveStatus.STALE);
        check(backing.writes == 1 && Arrays.equals(first.encode(), backing.bytes));
        CustomRemoteStore.State known = store.load();
        check(known.status == CustomRemoteStore.LoadStatus.READY && known.library.remotes.size() == 1);
        CustomRemoteStore foreign = new CustomRemoteStore(new Fake());
        check(foreign.save(known, first) == CustomRemoteStore.SaveStatus.RELOAD_REQUIRED);
        backing.bytes = new byte[] {1, 2, 3};
        CustomRemoteStore.State damaged = store.load();
        check(damaged.status == CustomRemoteStore.LoadStatus.INVALID && damaged.library == null);
        check(store.save(damaged, first) == CustomRemoteStore.SaveStatus.RELOAD_REQUIRED);
        check(store.save(known, first) == CustomRemoteStore.SaveStatus.STALE);
        check(Arrays.equals(backing.bytes, new byte[] {1,2,3}) && backing.writes == 1);
        backing.failRead = true;
        CustomRemoteStore.State unavailable = store.load();
        check(unavailable.status == CustomRemoteStore.LoadStatus.IO_ERROR);
        check(store.save(unavailable, first) == CustomRemoteStore.SaveStatus.RELOAD_REQUIRED);
        check(backing.writes == 1);
        System.out.println("Custom remote storage: failed commit, conflict, damaged read and no overwrite PASS");
    }
}
