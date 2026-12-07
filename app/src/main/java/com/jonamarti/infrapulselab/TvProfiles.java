package com.jonamarti.infrapulselab;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Small, traceable candidate catalog, not a claim of compatibility with every TV. */
public final class TvProfiles {
    private TvProfiles() {}
    public static final class Profile {
        public final String id, name, reference;
        public final Map<String,IrSignal> buttons;
        Profile(String id,String name,String reference,Map<String,IrSignal> buttons) {
            this.id=id; this.name=name; this.reference=reference;
            this.buttons=Collections.unmodifiableMap(new LinkedHashMap<>(buttons));
        }
        @Override public String toString(){return name;}
    }
    public static List<Profile> all() {
        List<Profile> p=new ArrayList<>();
        p.add(samsung()); p.add(lg()); p.add(sony());
        return Collections.unmodifiableList(p);
    }
    private static Profile samsung() {
        Map<String,IrSignal> m=new LinkedHashMap<>();
        String[] names={"Encendido","Fuente","Vol +","Vol −","Silencio","Canal +","Canal −","Menú","↑","←","OK","→","↓","Atrás","Salir","Rojo","Verde","Amarillo","Azul","Play","Pausa"};
        int[] codes={0x40,0x80,0xe0,0xd0,0xf0,0x48,0x08,0x58,0x06,0xa6,0x16,0x46,0x86,0x1a,0xb4,0x36,0x28,0xa8,0x68,0xe2,0x52};
        for(int i=0;i<names.length;i++) samsungKey(m,names[i],codes[i]);
        int[] digits={0x88,0x20,0xa0,0x60,0x10,0x90,0x50,0x30,0xb0,0x70};
        for(int i=0;i<10;i++) samsungKey(m,Integer.toString(i),digits[i]);
        return new Profile("samsung32","Samsung · IR clásico","https://github.com/iwanders/IR_control/blob/master/ir_control/codes/samsung_tv.txt",m);
    }
    private static void samsungKey(Map<String,IrSignal> m,String name,int c) {
        m.put(name,TvProtocols.samsungLegacy(38000,0xe0e00000L|((long)c<<8)|(c^255),"Samsung · "+name));
    }
    private static Profile lg() {
        Map<String,IrSignal> m=new LinkedHashMap<>();
        String[] names={"Encendido","Fuente","Vol +","Vol −","Silencio","Canal +","Canal −","Ajustes","Home","↑","←","OK","→","↓","Atrás","Salir","Rojo","Verde","Amarillo","Azul","Play","Pausa"};
        int[] codes={0x10,0xd0,0x40,0xc0,0x90,0x00,0x80,0xc2,0x3e,0x02,0xe0,0x22,0x60,0x82,0x14,0xda,0x4e,0x8e,0xc6,0x86,0x0d,0x5d};
        for(int i=0;i<names.length;i++) lgKey(m,names[i],codes[i]);
        int[] digits={0x08,0x88,0x48,0xc8,0x28,0xa8,0x68,0xe8,0x18,0x98};
        for(int i=0;i<10;i++) lgKey(m,Integer.toString(i),digits[i]);
        return new Profile("lg-nec","LG · NEC clásico","https://gist.github.com/ledoge/ab78723efdaa00e6815e30d1792790fd",m);
    }
    private static void lgKey(Map<String,IrSignal> m,String name,int c) {
        m.put(name,TvProtocols.legacyNec(38000,0x20df0000L|((long)c<<8)|(c^255),"LG · "+name));
    }
    private static Profile sony() {
        Map<String,IrSignal> m=new LinkedHashMap<>();
        String[] names={"Encendido","Fuente","Vol +","Vol −","Silencio","Canal +","Canal −","OK","Guía","Rojo","Verde","Amarillo","Azul"};
        int[] codes={21,37,18,19,20,16,17,11,96,76,77,78,79};
        for(int i=0;i<names.length;i++) sonyKey(m,names[i],codes[i]);
        for(int i=0;i<10;i++) sonyKey(m,Integer.toString(i),(i+9)%10);
        return new Profile("sony-sirc12","Sony · SIRC 12 bits","https://www.benryves.com/uploads/files/bbcbasic/manual/Appendix_SIRCS_Command_and_Device_Codes.htm",m);
    }
    private static void sonyKey(Map<String,IrSignal> m,String name,int c) {
        m.put(name,TvProtocols.sony12(40000,1,c,"Sony · "+name));
    }
}
