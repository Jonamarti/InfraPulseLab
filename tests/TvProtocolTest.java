import com.jonamarti.infrapulselab.*;
import java.util.*;
public final class TvProtocolTest {
    static int checks;
    static void ok(boolean b,String m){checks++;if(!b)throw new AssertionError(m);}
    static void rejects(Runnable r){boolean bad=false;try{r.run();}catch(IllegalArgumentException e){bad=true;}ok(bad,"invalid input rejected");}
    static long legacyBits(IrSignal s){
        int[] p=s.pattern();ok(p.length==67,"32 bit pattern");
        long v=0;for(int i=0;i<32;i++){ok(p[2+i*2]==560,"mark");int x=p[3+i*2];ok(x==560||x==1690,"space");v=(v<<1)|(x==1690?1:0);}
        return v;
    }
    static int sonyBits(IrSignal s,int frame){
        int[] p=s.pattern();int off=frame*26;
        ok(p[off]==2400&&p[off+1]==600,"SIRC header");
        int total=0,bits=0;for(int i=0;i<26;i++)total+=p[off+i];
        ok(total==45000,"SIRC repeat period");
        for(int i=0;i<12;i++){
            int mark=p[off+2+2*i];ok(mark==600||mark==1200,"SIRC mark");
            if(i<11)ok(p[off+3+2*i]==600,"SIRC space");
            if(mark==1200)bits|=1<<i;
        }
        return bits;
    }
    public static void main(String[] args){
        List<TvProfiles.Profile> p=TvProfiles.all();
        ok(p.size()==3,"initial catalog");
        IrSignal samsung=p.get(0).buttons.get("Encendido"),lg=p.get(1).buttons.get("Encendido"),sony=p.get(2).buttons.get("Encendido");
        ok(samsung.pattern()[0]==4500&&samsung.hz==38000,"Samsung header/carrier");
        ok(legacyBits(samsung)==0xe0e040bfL,"Samsung power known vector");
        ok(lg.pattern()[0]==9000&&lg.hz==38000,"LG NEC header/carrier");
        ok(legacyBits(lg)==0x20df10efL,"LG power known vector");
        ok(legacyBits(p.get(0).buttons.get("Vol +"))==0xe0e0e01fL,"Samsung volume known vector");
        ok(legacyBits(p.get(1).buttons.get("Vol +"))==0x20df40bfL,"LG volume known vector");
        ok(sony.hz==40000&&sony.pattern().length==78,"Sony three frames");
        for(int i=0;i<3;i++)ok(sonyBits(sony,i)==(128|21),"Sony power known vector");
        ok(sonyBits(p.get(2).buttons.get("1"),0)==128,"Sony digit 1");
        ok(sonyBits(p.get(2).buttons.get("0"),0)==137,"Sony digit 0");
        ok(legacyBits(TvProtocols.extendedNec(38000,0x1234,0x56))==0x2c486a95L,"NEC extended wire order");
        ok(legacyBits(TvProtocols.samsung(38000,0x0707,0x02))==0xe0e040bfL,"Samsung LSB API");
        for(TvProfiles.Profile profile:p){
            ok(profile.buttons.containsKey("Encendido"),"power available");
            for(int i=0;i<10;i++)ok(profile.buttons.containsKey(""+i),"digit available");
            Set<IrSignal> unique=new HashSet<>();
            for(IrSignal s:profile.buttons.values()){
                ok(unique.add(s),"unique command");
                ok(s.equals(IrSignal.decode(s.encode())),"round trip");
                int sum=0;for(int x:s.pattern()){ok(x>0,"positive duration");sum+=x;}
                ok(sum<2000000,"duration limit");
            }
        }
        rejects(()->TvProtocols.legacyNec(38000,0x20df1000L,"bad"));
        rejects(()->TvProtocols.samsungLegacy(38000,0xe0e04000L,"bad"));
        rejects(()->TvProtocols.sony12(40000,32,1,"bad"));
        rejects(()->TvProtocols.sony12(40000,1,128,"bad"));
        System.out.println("PASS: "+checks+" TV protocol and catalog assertions");
    }
}
