import com.jonamarti.infrapulselab.IrSignal;
import com.jonamarti.infrapulselab.Nec;
import java.util.Arrays;
import java.util.List;
import java.util.HashSet;

public final class ProtocolTest {
    static int checks;
    static void ok(boolean value, String message) { checks++; if (!value) throw new AssertionError(message); }
    static void rejects(Runnable r, String message) {
        boolean rejected = false;
        try { r.run(); } catch (IllegalArgumentException ex) { rejected = true; }
        ok(rejected, message);
    }
    static int decodeByte(int[] p, int index) {
        int result = 0;
        for (int i = 0; i < 8; i++) {
            int mark = p[2 + 2 * (index * 8 + i)], space = p[3 + 2 * (index * 8 + i)];
            if (mark != 560 || (space != 560 && space != 1690)) throw new AssertionError("invalid NEC symbol");
            if (space == 1690) result |= (1 << i);
        }
        return result;
    }
    public static void main(String[] args) {
        for (int a = 0; a < 256; a++) for (int c = 0; c < 256; c++) {
            int[] p = new Nec.Signal(38000, a, c).pattern();
            ok(p.length == 67 && p[0] == 9000 && p[1] == 4500 && p[66] == 560, "NEC framing");
            ok(decodeByte(p,0)==a && decodeByte(p,1)==(a^255) && decodeByte(p,2)==c && decodeByte(p,3)==(c^255), "NEC bytes/complements");
        }
        ok(Nec.hexByte("0xff") == 255, "hex parser");
        rejects(() -> Nec.hexByte("100"), "out of range byte");
        rejects(() -> new Nec.Signal(0,0,0), "nonpositive carrier");
        ok(Nec.sweep(38000,0,0,255).size()==256, "full command range");
        ok(Nec.grid(38000,0,1,0,255,512).size()==512, "bounded address/command grid");
        rejects(() -> Nec.grid(38000,0,255,0,255,512), "reject overlarge NEC grid");
        List<Nec.Signal> q = Nec.quick(38000,0);
        ok(q.size() == new HashSet<>(q).size(), "unique heuristic candidates");
        IrSignal base = IrSignal.nec(38000, 0, 69);
        ok(base.equals(IrSignal.decode(base.encode())), "storage round trip");
        IrSignal raw = new IrSignal(42000, IrSignal.parsePulses("100, 200; 300\n400"), "RAW");
        ok(Arrays.equals(raw.pattern(), new int[]{100,200,300,400}), "raw parser");
        int[] clone = raw.pattern(); clone[0] = 1000;
        ok(raw.pattern()[0] == 100, "immutable pulse data");
        rejects(() -> new IrSignal(38000,new int[]{0,5},"RAW"), "zero duration");
        rejects(() -> new IrSignal(38000,new int[]{-1},"RAW"), "negative duration");
        rejects(() -> new IrSignal(38000,new int[]{1_000_000,1_000_000},"RAW"), "two-second limit");
        rejects(() -> new IrSignal(38000,new int[]{Integer.MAX_VALUE,Integer.MAX_VALUE},"RAW"), "overflow protection");
        List<IrSignal.Range> ranges = Arrays.asList(new IrSignal.Range(30000,36000),new IrSignal.Range(38000,40000));
        ok(IrSignal.supported(36000,ranges) && !IrSignal.supported(37000,ranges) && IrSignal.supported(40000,ranges), "inclusive disjoint hardware ranges");
        List<IrSignal> scan = IrSignal.frequencySweep(base,35000,41000,1000,ranges,10);
        ok(scan.size()==5 && scan.get(0).hz==35000 && scan.get(1).hz==36000 && scan.get(2).hz==38000 && scan.get(4).hz==40000, "skip unsupported gap");
        ok(Arrays.equals(base.pattern(),scan.get(0).pattern()), "frequency changes carrier only");
        rejects(() -> IrSignal.frequencySweep(base,35000,41000,1000,ranges,4), "batch bound");
        rejects(() -> IrSignal.frequencySweep(base,37000,37000,1,ranges,10), "empty sweep");
        rejects(() -> IrSignal.frequencySweep(base,35000,41000,0,ranges,10), "invalid step");
        rejects(() -> IrSignal.frequencySweep(base,1,Integer.MAX_VALUE,1,ranges,10), "grid bound");
        System.out.println("PASS: " + checks + " assertions (including 65,536 NEC pairs)");
    }
}
