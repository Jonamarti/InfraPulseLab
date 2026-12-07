package com.jonamarti.infrapulselab;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/** Standard NEC: 8-bit address, its complement, command, its complement; LSB first. */
public final class Nec {
    private Nec() {}
    public static final class Signal {
        public final int hz, address, command;
        public Signal(int hz, int address, int command) {
            if (hz <= 0 || address < 0 || address > 255 || command < 0 || command > 255)
                throw new IllegalArgumentException("Frecuencia o byte fuera de rango");
            this.hz = hz; this.address = address; this.command = command;
        }
        public int[] pattern() {
            int[] p = new int[67];
            p[0] = 9000; p[1] = 4500;
            int n = 2;
            for (int b : new int[]{address, address ^ 255, command, command ^ 255}) {
                for (int i = 0; i < 8; i++) {
                    p[n++] = 560; p[n++] = ((b >>> i) & 1) == 1 ? 1690 : 560;
                }
            }
            p[n] = 560;
            return p;
        }
        public String encode() { return hz + "," + address + "," + command; }
        public static Signal decode(String value) {
            String[] p = value.split(",", -1);
            if (p.length != 3) throw new IllegalArgumentException("Señal inválida");
            return new Signal(Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2]));
        }
        @Override public String toString() { return String.format(Locale.ROOT, "NEC %02X:%02X · %d Hz", address, command, hz); }
        @Override public boolean equals(Object other) {
            if (!(other instanceof Signal)) return false;
            Signal s = (Signal) other;
            return hz == s.hz && address == s.address && command == s.command;
        }
        @Override public int hashCode() { return Objects.hash(hz, address, command); }
    }
    public static int hexByte(String text) {
        String s = text.trim().replaceFirst("(?i)^0x", "");
        if (!s.matches("[0-9a-fA-F]{1,2}")) throw new IllegalArgumentException("Usa un byte hexadecimal: 00–FF");
        return Integer.parseInt(s, 16);
    }
    public static List<Signal> sweep(int hz, int address, int start, int end) {
        if (start > end || start < 0 || end > 255) throw new IllegalArgumentException("Intervalo de comandos inválido");
        List<Signal> result = new ArrayList<>();
        for (int c = start; c <= end; c++) result.add(new Signal(hz, address, c));
        return result;
    }
    public static List<Signal> grid(int hz, int startAddress, int endAddress, int startCommand, int endCommand, int limit) {
        if (startAddress < 0 || endAddress > 255 || startAddress > endAddress ||
            startCommand < 0 || endCommand > 255 || startCommand > endCommand || limit <= 0)
            throw new IllegalArgumentException("Intervalos NEC inválidos");
        long count = (long)(endAddress - startAddress + 1) * (endCommand - startCommand + 1);
        if (count > limit) throw new IllegalArgumentException("Reduce el lote a " + limit + " tramas como máximo");
        List<Signal> result = new ArrayList<>();
        for (int a = startAddress; a <= endAddress; a++) result.addAll(sweep(hz, a, startCommand, endCommand));
        return result;
    }
    /** Heuristic only: not manufacturer-confirmed codes. */
    public static List<Signal> quick(int hz, int preferredAddress) {
        Set<Integer> addresses = new LinkedHashSet<>();
        for (int a : new int[]{preferredAddress, 0x00, 0x01, 0x04, 0x08, 0x10, 0x20, 0x40, 0x80, 0xEF, 0xFF}) addresses.add(a);
        int[] commands = {0x45, 0x46, 0x47, 0x44, 0x40, 0x43, 0x07, 0x15, 0x09, 0x16, 0x19, 0x0D, 0x0C, 0x18, 0x5E, 0x08, 0x1C, 0x5A, 0x00, 0x01, 0x02, 0x03, 0x04, 0x05, 0x06, 0x0A, 0x10, 0x12, 0x20};
        List<Signal> result = new ArrayList<>();
        for (int c : commands) for (int a : addresses) result.add(new Signal(hz, a, c));
        return result;
    }
}
