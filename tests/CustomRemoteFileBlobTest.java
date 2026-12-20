import com.jonamarti.infrapulselab.CustomRemoteFileBlob;
import com.jonamarti.infrapulselab.CustomRemoteStore.WriteResult;
import java.io.*;
import java.util.Arrays;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

public class CustomRemoteFileBlobTest {
    static final class FakeAtomic implements CustomRemoteFileBlob.AtomicAccess {
        byte[] committed;
        boolean fail, drop;
        int reads;
        public InputStream openExisting() {
            if (committed == null) return null;
            return new ByteArrayInputStream(committed) {
                @Override public synchronized int read(byte[] b, int off, int len) {
                    int n = super.read(b, off, len);
                    if (n > 0) reads += n;
                    return n;
                }
            };
        }
        public void replace(byte[] bytes) throws IOException {
            if (fail) throw new IOException("synthetic staged failure");
            if (!drop) committed = bytes.clone();
        }
    }
    static void expect(boolean b) { if (!b) throw new AssertionError(); }
    static void errors(IOAction f) throws Exception {
        try { f.run(); } catch(IOException expected) { return; }
        throw new AssertionError("missing I/O failure");
    }
    interface IOAction { void run() throws Exception; }
    public static void main(String[] args) throws Exception {
        FakeAtomic f = new FakeAtomic();
        CustomRemoteFileBlob a = new CustomRemoteFileBlob(f), b = new CustomRemoteFileBlob(f);
        expect(a.read()==null);
        byte[] old = {7}; byte[] next = {8};
        expect(a.compareAndSet(null,old)==WriteResult.SAVED);
        expect(Arrays.equals(old,b.read()));
        expect(b.compareAndSet(null,next)==WriteResult.CONFLICT);
        f.fail=true;
        errors(()->a.compareAndSet(old,next));
        expect(Arrays.equals(old,a.read()));
        f.fail=false; f.drop=true;
        errors(()->a.compareAndSet(old,next));
        expect(Arrays.equals(old,b.read()));
        f.drop=false;
        f.committed=new byte[CustomRemoteFileBlob.MAX_BYTES+10000];
        f.reads=0;
        errors(()->a.read());
        expect(f.reads==CustomRemoteFileBlob.MAX_BYTES+1);
        errors(()->b.compareAndSet(null,next));
        expect(f.committed.length==CustomRemoteFileBlob.MAX_BYTES+10000);
        f.committed=new byte[0];
        expect(a.read().length==0); // present corrupt content is not absent
        f.committed=old.clone();
        ExecutorService workers=Executors.newFixedThreadPool(2);
        CountDownLatch start=new CountDownLatch(1);
        AtomicInteger winners=new AtomicInteger();
        try {
            Future<?> fa=workers.submit(()->{start.await(); if(a.compareAndSet(old,next)==WriteResult.SAVED)winners.incrementAndGet();return null;});
            Future<?> fb=workers.submit(()->{start.await(); if(b.compareAndSet(old,new byte[]{9})==WriteResult.SAVED)winners.incrementAndGet();return null;});
            start.countDown();
            fa.get(4,TimeUnit.SECONDS); fb.get(4,TimeUnit.SECONDS);
            expect(winners.get()==1);
            expect(a.read()[0]==8 || a.read()[0]==9);
        } finally { workers.shutdownNow(); }
        System.out.println("CustomRemoteFileBlobTest OK (bounded read, rollback, false finish, process-wide CAS)");
    }
}
