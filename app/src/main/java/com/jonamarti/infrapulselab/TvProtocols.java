package com.jonamarti.infrapulselab;

/** Independent encoders for documented consumer IR formats. */
public final class TvProtocols {
    private TvProtocols() {}
    private static void byteCheck(int b) {
        if (b < 0 || b > 255) throw new IllegalArgumentException("Byte fuera de rango");
    }
    public static int reverseByte(int b) {
        byteCheck(b);
        return Integer.reverse(b) >>> 24;
    }
    /** Conventional legacy display-order hex code (first transmitted bit is bit 31). */
    public static IrSignal legacyNec(int hz, long code, String label) {
        checkCode(code);
        int a = (int)(code >>> 24) & 255, ai = (int)(code >>> 16) & 255;
        int c = (int)(code >>> 8) & 255, ci = (int)code & 255;
        if ((a ^ ai) != 255 || (c ^ ci) != 255)
            throw new IllegalArgumentException("Complementos NEC inválidos");
        return new IrSignal(hz, new Nec.Signal(hz, reverseByte(a), reverseByte(c)).pattern(), label);
    }
    public static IrSignal extendedNec(int hz, int address, int command) {
        if (address < 0 || address > 65535) throw new IllegalArgumentException("Dirección de 16 bits inválida");
        byteCheck(command);
        long bits = ((long)(command ^ 255) << 24) | ((long)command << 16) | address;
        return distance(hz, bits, true, 9000, 4500, "NEC extendido");
    }
    public static IrSignal samsungLegacy(int hz, long code, String label) {
        checkCode(code);
        int c = (int)(code >>> 8) & 255;
        if ((c ^ ((int)code & 255)) != 255) throw new IllegalArgumentException("Complemento Samsung inválido");
        return distance(hz, code, false, 4500, 4500, label);
    }
    public static IrSignal samsung(int hz, int address, int command) {
        if (address < 0 || address > 65535) throw new IllegalArgumentException("Dirección Samsung inválida");
        byteCheck(command);
        long bits = ((long)(command ^ 255) << 24) | ((long)command << 16) | address;
        return distance(hz, bits, true, 4500, 4500, "Samsung32");
    }
    private static void checkCode(long code) {
        if (code < 0 || code > 0xffffffffL) throw new IllegalArgumentException("Código de 32 bits inválido");
    }
    private static IrSignal distance(int hz, long bits, boolean lsb, int header, int space, String label) {
        int[] p = new int[67]; p[0] = header; p[1] = space;
        for (int i = 0; i < 32; i++) {
            p[2+2*i] = 560; p[3+2*i] = ((bits >>> (lsb ? i : 31-i)) & 1) == 1 ? 1690 : 560;
        }
        p[66] = 560;
        return new IrSignal(hz, p, label);
    }
    /** SIRC 12 bits: 7 command bits then 5 address bits; three complete frames, 45 ms start-to-start. */
    public static IrSignal sony12(int hz, int address, int command, String label) {
        if (address < 0 || address > 31 || command < 0 || command > 127)
            throw new IllegalArgumentException("SIRC requiere dirección de 5 bits y comando de 7 bits");
        int data = (address << 7) | command;
        int[] frame = new int[26];
        frame[0] = 2400; frame[1] = 600;
        int duration = 3000;
        for (int i=0; i<12; i++) {
            frame[2+i*2] = ((data >>> i) & 1) == 1 ? 1200 : 600;
            frame[3+i*2] = 600;
            duration += frame[2+i*2] + 600;
        }
        frame[25] += 45000 - duration;
        int[] p = new int[78];
        for (int repeat=0; repeat<3; repeat++) System.arraycopy(frame,0,p,repeat*26,26);
        return new IrSignal(hz,p,label);
    }
}
