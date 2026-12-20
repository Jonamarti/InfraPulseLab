package com.jonamarti.infrapulselab;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.hardware.ConsumerIrManager;
import android.os.Bundle;
import android.os.SystemClock;
import android.text.InputType;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Offline, foreground-only transmitter. Every transmission requires an explicit action. */
public final class MainActivity extends Activity {
    private static final String[] VELA={"Encendido / apagado","Iluminación","Intensidad de luz","Modo difusión"};
    private final List<TvProfiles.Profile> tv=TvProfiles.all();
    private final List<IrSignal.Range> ranges=new ArrayList<>();
    private final List<IrSignal> history=new ArrayList<>();
    private final List<Button> sendButtons=new ArrayList<>();
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private ConsumerIrManager ir;
    private SharedPreferences prefs;
    private LinearLayout root,body,section;
    private TextView status,hardware,selectedText;
    private Button stop;
    private volatile Job job;
    private boolean destroyed,ready;
    private IrSignal selected;
    private int screen=0,profileIndex=0;
    private EditText hz,address,command,raw,delay,a0,a1,c0,c1,f0,f1,step;
    private static final class Job {volatile boolean cancelled;}

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        prefs=getSharedPreferences("infra_pulse_lab",MODE_PRIVATE);
        profileIndex=Math.max(0,Math.min(tv.size()-1,prefs.getInt("tv_profile",0)));
        ir=(ConsumerIrManager)getSystemService(Context.CONSUMER_IR_SERVICE);
        root=column(); root.setPadding(dp(12),dp(8),dp(12),dp(8)); setContentView(root);
        TextView heading=text(root,"InfraPulseLab",24); heading.setTextColor(0xffe0b37c);
        hardware=text(root,"",12);
        status=text(root,"Listo. No se emiten señales automáticamente.",14);
        stop=button(root,"DETENER",this::cancel,false); stop.setEnabled(false);
        LinearLayout nav=row(root);
        button(nav,"TV",()->switchScreen(0),false);
        button(nav,"Vela",()->switchScreen(1),false);
        button(nav,"Laboratorio",()->switchScreen(2),false);
        button(root,"Mis mandos",()->{
            if(job==null) startActivity(new Intent(this,CustomRemotesActivity.class));
            else toast("Detén primero la transmisión");
        },false);
        ScrollView scroll=new ScrollView(this);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        body=column(); scroll.addView(body);
        refreshHardware(); render();
    }

    private void switchScreen(int next) {
        if(job!=null){toast("Detén primero la transmisión");return;}
        screen=next;render();
    }
    private void render() {
        body.removeAllViews(); sendButtons.clear(); selectedText=null;
        if(screen==0) television(); else if(screen==1) vela(); else laboratory();
        updateControls();
    }
    private void television() {
        TvProfiles.Profile p=tv.get(profileIndex);
        block("Mando de televisión","Perfil candidato: "+p.name+". La compatibilidad depende del modelo.");
        button(section,"Seleccionar marca / perfil",()->{
            if(job!=null)return;
            String[] names=new String[tv.size()];
            for(int i=0;i<names.length;i++)names[i]=tv.get(i).name;
            new AlertDialog.Builder(this).setTitle("Perfil de TV").setSingleChoiceItems(names,profileIndex,(d,w)->{
                profileIndex=w; prefs.edit().putInt("tv_profile",w).apply();d.dismiss();render();
            }).setNegativeButton("Cancelar",null).show();
        },false);
        text(section,prefs.getBoolean("confirmed_"+p.id,false)?"Perfil marcado como comprobado por ti.":"Perfil sin comprobar. Prueba primero encendido o volumen.",13);
        button(section,"Probar encendido",()->checked(()->single(p.buttons.get("Encendido"))),true);
        button(section,"Confirmar que responde",()->{
            if(job!=null)return;
            new AlertDialog.Builder(this).setTitle("Confirmar perfil")
              .setMessage("¿Has observado una respuesta de tu propia televisión con este perfil? Esto no valida todos los botones.")
              .setNegativeButton("Cancelar",null).setPositiveButton("Confirmar",(d,w)->{prefs.edit().putBoolean("confirmed_"+p.id,true).apply();render();}).show();
        },false);
        button(section,"Olvidar confirmación",()->{if(job==null){prefs.edit().remove("confirmed_"+p.id).apply();render();}},false);
        block("Controles","Cada pulsación emite una trama (Sony: tres repeticiones del protocolo).");
        for(String[] group:new String[][]{
            {"Encendido","Fuente","Silencio"},{"Vol +","Canal +","Vol −","Canal −"},
            {"1","2","3"},{"4","5","6"},{"7","8","9"},{"0","OK"},{"↑","Home","Menú","Ajustes"},
            {"←","OK","→"},{"↓","Atrás","Salir"},{"Guía","Play","Pausa"},{"Rojo","Verde","Amarillo","Azul"}}) {
            LinearLayout r=row(section); boolean any=false;
            for(String key:group)if(p.buttons.containsKey(key)){
                any=true;
                button(r,key,()->checked(()->single(p.buttons.get(key))),true);
            }
            if(!any)section.removeView(r);
        }
        text(section,"Referencia de códigos:\n"+p.reference,12);
        block("Identificación de marca","Si desconoces la marca, elige una candidata y prueba su botón de encendido manualmente. No se lanzan barridos automáticos de TV.");
    }
    private void vela() {
        block("Vela SC5515","Los códigos originales siguen sin confirmar. Asigna las señales que hayas comprobado en el laboratorio.");
        for(int i=0;i<VELA.length;i++){
            final int slot=i;IrSignal saved=loadSlot(slot);
            Button b=button(section,VELA[i]+"\n"+(saved==null?"Sin código":saved.toString()),()->checked(()->{
                IrSignal s=loadSlot(slot);if(s==null)throw new IllegalArgumentException("Asigna primero una señal");single(s);
            }),true);
            b.setOnLongClickListener(v->{
                if(job!=null)return true;
                IrSignal s=loadSlot(slot);if(s==null)return true;
                new AlertDialog.Builder(this).setTitle(VELA[slot]).setMessage(s+"\n"+s.pulseText())
                    .setNegativeButton("Cerrar",null).setPositiveButton("Borrar",(d,w)->{prefs.edit().remove("slot_"+slot).apply();render();}).show();
                return true;
            });
        }
        block("Asignación","Selecciona o repite una señal reciente. Guarda solo las que hayas probado.");
        selectionControls();
    }
    private void laboratory() {
        block("Hardware","Rangos de portadora declarados por Android. No es un receptor IR.");
        button(section,"Consultar de nuevo",()->{if(job==null){refreshHardware();updateControls();}},false);
        block("Generación manual","Frecuencia en Hz; dirección y comando en hexadecimal.");
        hz=field(section,"Frecuencia","38000",true);
        LinearLayout presets=row(section);
        for(int f:new int[]{36000,38000,40000,56000})button(presets,f/1000+" kHz",()->hz.setText(Integer.toString(f)),false);
        address=field(section,"Dirección (hex)","00",false);
        command=field(section,"Comando (hex)","45",false);
        button(section,"Emitir NEC estándar",()->checked(()->single(enteredNec())),true);
        button(section,"Emitir NEC extendido",()->checked(()->single(TvProtocols.extendedNec(num(hz),hex(address,65535),hex(command,255)))),true);
        button(section,"Emitir Samsung32 (dirección de 16 bits)",()->checked(()->single(TvProtocols.samsung(num(hz),hex(address,65535),hex(command,255)))),true);
        button(section,"Emitir Sony SIRC12",()->checked(()->single(TvProtocols.sony12(num(hz),hex(address,31),hex(command,127),"SIRC12 manual"))),true);
        raw=field(section,"RAW: pulsos y pausas alternos (µs)","9000,4500,560,560,560,1690,560",false);
        raw.setSingleLine(false);
        button(section,"Emitir RAW",()->checked(()->single(enteredRaw())),true);
        button(section,"Pulso de prueba de 1 ms",()->checked(()->single(new IrSignal(num(hz),new int[]{1000,1000},"Pulso"))),true);
        block("Descubrimiento NEC","Hipótesis para aparatos propios sin códigos conocidos. Aísla el dispositivo de otros receptores.");
        delay=field(section,"Pausa entre tramas (350–5000 ms)","900",true);
        button(section,"Probar candidatos NEC",()->checked(()->confirm(necList(Nec.quick(num(hz),hex(address,255))),"Candidatos NEC")),true);
        a0=field(section,"Primera dirección (hex)","00",false); a1=field(section,"Última dirección (hex)","01",false);
        c0=field(section,"Primer comando (hex)","00",false); c1=field(section,"Último comando (hex)","FF",false);
        button(section,"Explorar dirección actual",()->checked(()->confirm(necList(Nec.sweep(num(hz),hex(address,255),hex(c0,255),hex(c1,255))),"Comandos NEC")),true);
        button(section,"Explorar lote de direcciones",()->checked(()->confirm(necList(Nec.grid(num(hz),hex(a0,255),hex(a1,255),hex(c0,255),hex(c1,255),512)),"Direcciones y comandos")),true);
        block("Barrido de portadoras","La trama permanece constante. Omite frecuencias no admitidas.");
        f0=field(section,"Desde (Hz)","36000",true); f1=field(section,"Hasta (Hz)","40000",true); step=field(section,"Paso (Hz)","500",true);
        button(section,"Barrer frecuencias NEC",()->checked(()->sweep(enteredNec())),true);
        button(section,"Barrer frecuencias RAW",()->checked(()->sweep(enteredRaw())),true);
        block("Resultados","El teléfono no detecta automáticamente la respuesta. Detén la prueba al verla.");
        selectionControls();
    }
    private void selectionControls(){
        selectedText=text(section,"",14); showSelected();
        button(section,"Seleccionar señal reciente",()->{
            if(job!=null||history.isEmpty()){toast("No hay resultados disponibles");return;}
            List<IrSignal> snap=new ArrayList<>(history);String[] names=new String[snap.size()];
            for(int i=0;i<snap.size();i++)names[i]=snap.get(i).toString();
            new AlertDialog.Builder(this).setTitle("Historial de esta sesión").setItems(names,(d,w)->{selected=snap.get(w);showSelected();}).show();
        },false);
        button(section,"Repetir seleccionada",()->checked(()->{if(selected==null)throw new IllegalArgumentException("Selecciona una señal");single(selected);}),true);
        button(section,"Asignar seleccionada al Vela",()->{
            if(job!=null||selected==null){toast("Selecciona una señal comprobada");return;}
            IrSignal s=selected;
            new AlertDialog.Builder(this).setTitle("Asignar "+s).setItems(VELA,(d,w)->{
                new AlertDialog.Builder(this).setTitle("Confirmar "+VELA[w]).setMessage("Sustituye el código guardado solo si has comprobado esta función.")
                  .setNegativeButton("Cancelar",null).setPositiveButton("Guardar",(dd,ww)->{prefs.edit().putString("slot_"+w,s.encode()).apply();toast("Guardado");if(screen==1)render();}).show();
            }).show();
        },false);
    }
    private void showSelected(){if(selectedText!=null)selectedText.setText(selected==null?"Sin señal seleccionada":selected.toString()+" · "+selected.pattern().length+" duraciones");}
    private IrSignal loadSlot(int slot){try{String s=prefs.getString("slot_"+slot,null);return s==null?null:IrSignal.decode(s);}catch(RuntimeException e){return null;}}
    private void refreshHardware(){
        ranges.clear();ready=false;
        try{
            if(ir==null||!ir.hasIrEmitter()){hardware.setText("Sin emisor IR detectado.");return;}
            ConsumerIrManager.CarrierFrequencyRange[] found=ir.getCarrierFrequencies();
            if(found!=null)for(ConsumerIrManager.CarrierFrequencyRange r:found)
                if(r.getMinFrequency()>0&&r.getMaxFrequency()>=r.getMinFrequency())ranges.add(new IrSignal.Range(r.getMinFrequency(),r.getMaxFrequency()));
            ready=!ranges.isEmpty();hardware.setText(ready?"IR disponible · "+ranges:"IR detectado, rangos no disponibles; emisión bloqueada.");
        }catch(RuntimeException e){hardware.setText("No se pudo consultar IR: "+message(e));}
    }
    private void updateControls(){
        for(Button b:sendButtons)b.setEnabled(ready&&job==null);
        stop.setEnabled(job!=null&&!job.cancelled);
    }
    private IrSignal enteredNec(){return IrSignal.nec(num(hz),hex(address,255),hex(command,255));}
    private IrSignal enteredRaw(){return new IrSignal(num(hz),IrSignal.parsePulses(raw.getText().toString()),"RAW");}
    private static List<IrSignal> necList(List<Nec.Signal> ns){
        List<IrSignal> r=new ArrayList<>();for(Nec.Signal n:ns)r.add(IrSignal.nec(n.hz,n.address,n.command));return r;
    }
    private void sweep(IrSignal base){confirm(IrSignal.frequencySweep(base,num(f0),num(f1),num(step),ranges,512),"Barrido de frecuencias");}
    private void validate(IrSignal s){
        if(!ready||!IrSignal.supported(s.hz,ranges))throw new IllegalArgumentException("El teléfono no declara compatible la portadora de "+s.hz+" Hz");
    }
    private void single(IrSignal s){start(Collections.singletonList(s),0);}
    private void confirm(List<IrSignal> signals,String title){
        if(job!=null)throw new IllegalStateException("Ya hay una transmisión");
        for(IrSignal s:signals)validate(s);
        int ms=num(delay);if(ms<350||ms>5000)throw new IllegalArgumentException("Pausa entre 350 y 5000 ms");
        new AlertDialog.Builder(this).setTitle(title).setMessage(signals.size()+" señales, pausa "+ms+" ms. Apunta solo al aparato propio y detén al observar una respuesta.")
            .setNegativeButton("Cancelar",null).setPositiveButton("Iniciar",(d,w)->checked(()->start(signals,ms))).show();
    }
    private void start(List<IrSignal> signals,int gap){
        if(job!=null)throw new IllegalStateException("Ya hay una transmisión");
        if(signals.isEmpty()||signals.size()>512)throw new IllegalArgumentException("Lote inválido");
        for(IrSignal s:signals)validate(s);
        Job j=new Job();job=j;updateControls();status.setText("Transmitiendo…");
        if(signals.size()>1)getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        worker.execute(()->{
            int sent=0;String failure=null;
            try{
                for(IrSignal s:signals){
                    if(j.cancelled)break;
                    ir.transmit(s.hz,s.pattern());
                    int index=++sent;
                    runOnUiThread(()->{
                        if(destroyed||job!=j)return;
                        history.remove(s);history.add(0,s);while(history.size()>32)history.remove(history.size()-1);
                        selected=s;showSelected();status.setText(index+"/"+signals.size()+" · "+s);
                    });
                    if(index<signals.size()){
                        long until=SystemClock.elapsedRealtime()+gap;
                        while(!j.cancelled&&SystemClock.elapsedRealtime()<until)SystemClock.sleep(Math.min(50L,Math.max(1L,until-SystemClock.elapsedRealtime())));
                    }
                }
            }catch(RuntimeException e){failure=message(e);}
            final int count=sent; final String error=failure;
            runOnUiThread(()->{
                if(destroyed||job!=j)return;
                job=null;getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                status.setText(error==null?(j.cancelled?"Detenido":"Enviado")+" · "+count+"/"+signals.size()+"; comprueba el aparato.":"Error: "+error);
                updateControls();
            });
        });
    }
    private void cancel(){Job j=job;if(j!=null){j.cancelled=true;status.setText("Deteniendo al finalizar la trama actual…");stop.setEnabled(false);}}
    @Override protected void onStop(){cancel();super.onStop();}
    @Override protected void onDestroy(){destroyed=true;cancel();worker.shutdown();super.onDestroy();}
    private void checked(Runnable r){try{r.run();}catch(RuntimeException e){toast(message(e));}}
    private static String message(Throwable t){return t.getMessage()==null?t.getClass().getSimpleName():t.getMessage();}
    private void toast(String msg){Toast.makeText(this,msg,Toast.LENGTH_LONG).show();}
    private int dp(int d){return (int)(getResources().getDisplayMetrics().density*d+.5f);}
    private int num(EditText e){return Integer.parseInt(e.getText().toString().trim());}
    private int hex(EditText e,int max){
        String s=e.getText().toString().trim().replaceFirst("(?i)^0x","");
        if(!s.matches("[0-9a-fA-F]{1,4}"))throw new IllegalArgumentException("Hexadecimal inválido");
        int v=Integer.parseInt(s,16);if(v>max)throw new IllegalArgumentException("Valor hexadecimal fuera de rango");return v;
    }
    private LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private LinearLayout row(LinearLayout p){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);p.addView(l);return l;}
    private TextView text(LinearLayout p,String value,int size){TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setPadding(0,dp(4),0,dp(4));p.addView(t);return t;}
    private void block(String title,String description){
        section=column();section.setPadding(dp(6),dp(12),dp(6),dp(10));body.addView(section);
        text(section,title,20).setTextColor(0xffe0b37c);text(section,description,13);
    }
    private EditText field(LinearLayout p,String name,String value,boolean numeric){
        TextView label=text(p,name,12);EditText e=new EditText(this);e.setId(View.generateViewId());label.setLabelFor(e.getId());
        e.setInputType(numeric?InputType.TYPE_CLASS_NUMBER:InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);e.setSingleLine(true);e.setText(value);p.addView(e);return e;
    }
    private Button button(LinearLayout p,String title,Runnable run,boolean emission){
        Button b=new Button(this);b.setAllCaps(false);b.setText(title);b.setTextSize(13);b.setMinHeight(dp(48));b.setMinWidth(0);b.setMinimumWidth(0);b.setPadding(dp(3),dp(4),dp(3),dp(4));
        b.setOnClickListener(v->run.run());
        p.addView(b,p.getOrientation()==LinearLayout.HORIZONTAL?new LinearLayout.LayoutParams(0,-2,1):new LinearLayout.LayoutParams(-1,-2));
        if(emission)sendButtons.add(b);return b;
    }
}
