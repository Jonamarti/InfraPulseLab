package com.jonamarti.infrapulselab;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Arrays;

/** An immutable carrier and alternating mark/space durations, in microseconds. */
public final class IrSignal {
    public final int hz;
    public final String label;
    private final int[] pulses;

    public IrSignal(int hz, int[] pulses, String label) {
        if (hz <= 0) throw new IllegalArgumentException("La frecuencia debe ser positiva");
        if (pulses == null || pulses.length == 0) throw new IllegalArgumentException("Introduce al menos un pulso");
        long total = 0;
        for (int pulse : pulses) {
            if (pulse <= 0) throw new IllegalArgumentException("Los pulsos deben ser positivos");
            total += pulse;
            if (total >= 2_000_000L) throw new IllegalArgumentException("La trama debe durar menos de 2 segundos");
        }
        this.hz = hz;
        this.pulses = pulses.clone();
        this.label = label == null ? "RAW" : label;
    }
    public int[] pattern() { return pulses.clone(); }
    public IrSignal at(int frequency) { return new IrSignal(frequency, pulses, label); }
    public String pulseText() {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < pulses.length; i++) {
            if (i > 0) b.append(',');
            b.append(pulses[i]);
        }
        return b.toString();
    }
    public static int[] parsePulses(String text) {
        if (text == null || text.trim().isEmpty()) throw new IllegalArgumentException("Introduce una trama de pulsos");
        String[] parts = text.trim().split("[\\s,;]+");
        if (parts.length > 20000) throw new IllegalArgumentException("Demasiados pulsos");
        int[] p = new int[parts.length];
        for (int i = 0; i < p.length; i++) p[i] = Integer.parseInt(parts[i]);
        return p;
    }
    public static IrSignal nec(int hz, int address, int command) {
        Nec.Signal n = new Nec.Signal(hz, address, command);
        return new IrSignal(hz, n.pattern(), String.format(Locale.ROOT, "NEC %02X:%02X", address, command));
    }
    public String encode() { return hz + "|" + label.replace('|', '/') + "|" + pulseText(); }
    public static IrSignal decode(String value) {
        String[] parts = value.split("\\|", 3);
        if (parts.length != 3) throw new IllegalArgumentException("Señal inválida");
        return new IrSignal(Integer.parseInt(parts[0]), parsePulses(parts[2]), parts[1]);
    }
    @Override public String toString() { return label + " · " + hz + " Hz"; }
    @Override public boolean equals(Object other) {
        if (!(other instanceof IrSignal)) return false;
        IrSignal s = (IrSignal) other;
        return hz == s.hz && Arrays.equals(pulses, s.pulses);
    }
    @Override public int hashCode() { return Objects.hash(hz, Arrays.hashCode(pulses)); }

    public static final class Range {
        public final int min, max;
        public Range(int min, int max) {
            if (min <= 0 || max < min) throw new IllegalArgumentException("Intervalo de frecuencia inválido");
            this.min = min; this.max = max;
        }
        @Override public String toString() { return min == max ? min + " Hz" : min + "–" + max + " Hz"; }
    }
    public static boolean supported(int hz, List<Range> ranges) {
        for (Range r : ranges) if (hz >= r.min && hz <= r.max) return true;
        return false;
    }
    public static List<IrSignal> frequencySweep(IrSignal base, int start, int end, int step, List<Range> ranges, int limit) {
        if (start <= 0 || end < start || step <= 0 || limit <= 0)
            throw new IllegalArgumentException("Intervalo o paso inválido");
        long grid = ((long) end - start) / step + 1;
        if (grid > 100_000L) throw new IllegalArgumentException("Reduce el intervalo o aumenta el paso");
        List<IrSignal> result = new ArrayList<>();
        for (long hz = start; hz <= end; hz += step) {
            if (supported((int) hz, ranges)) {
                if (result.size() == limit) throw new IllegalArgumentException("Reduce el intervalo: máximo " + limit + " emisiones por lote");
                result.add(base.at((int) hz));
            }
        }
        if (result.isEmpty()) throw new IllegalArgumentException("Ninguna frecuencia del barrido está admitida por el móvil");
        return result;
    }
}
