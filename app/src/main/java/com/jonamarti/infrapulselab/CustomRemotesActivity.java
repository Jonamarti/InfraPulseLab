package com.jonamarti.infrapulselab;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.InputType;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** A private library editor. Creating or viewing a remote does not start hardware. */
public final class CustomRemotesActivity extends Activity {
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private CustomRemoteStore store;
    private CustomRemoteStore.State loaded;
    private LinearLayout items;
    private TextView status;
    private Button add, reload;
    private boolean busy, closed;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        store = new CustomRemoteStore(new CustomRemoteFileBlob(new AndroidCustomRemoteFile(getApplicationContext())));
        ScrollView scroll = new ScrollView(this);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        int padding = Math.round(16 * getResources().getDisplayMetrics().density);
        body.setPadding(padding, padding, padding, padding);
        scroll.addView(body);
        setContentView(scroll);
        TextView title = label(body, "Mis mandos");
        title.setTextSize(24);
        label(body, "Biblioteca local. Ver o crear un mando no transmite ninguna señal.");
        status = label(body, "");
        add = button(body, "Crear mando vacío", this::askToCreate);
        reload = button(body, "Volver a leer", this::reloadLibrary);
        button(body, "Volver", this::finish);
        items = new LinearLayout(this);
        items.setOrientation(LinearLayout.VERTICAL);
        body.addView(items);
        reloadLibrary();
    }

    private void reloadLibrary() {
        if (busy || closed) return;
        busy = true;
        render("Leyendo biblioteca…");
        io.execute(() -> {
            CustomRemoteStore.State read = store.load();
            runOnUiThread(() -> applyResult(read, ""));
        });
    }

    private void applyResult(CustomRemoteStore.State read, String note) {
        if (closed) return;
        loaded = read;
        busy = false;
        render(note);
    }

    private void askToCreate() {
        if (busy || loaded == null || loaded.library == null) return;
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        EditText name = new EditText(this);
        name.setSingleLine(true);
        name.setHint("Nombre del mando");
        name.setFilters(new InputFilter[]{new InputFilter.LengthFilter(80)});
        form.addView(name);
        EditText count = new EditText(this);
        count.setInputType(InputType.TYPE_CLASS_NUMBER);
        count.setHint("Botones (1–16)");
        count.setText("4");
        count.setFilters(new InputFilter[]{new InputFilter.LengthFilter(2)});
        form.addView(count);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("Crear mando vacío")
                .setView(form).setNegativeButton("Cancelar", null)
                .setPositiveButton("Guardar", null).create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(view -> {
                    String chosenName = name.getText().toString().trim();
                    if (chosenName.isEmpty()) { name.setError("Indica un nombre"); return; }
                    int total;
                    try { total = Integer.parseInt(count.getText().toString()); }
                    catch (NumberFormatException invalid) { total = 0; }
                    if (total < 1 || total > 16) { count.setError("Indica un número entre 1 y 16"); return; }
                    dialog.dismiss();
                    saveNew(chosenName, total);
                }));
        dialog.show();
    }

    private void saveNew(String name, int count) {
        if (busy || closed || loaded == null || loaded.library == null) return;
        final CustomRemoteStore.State previous = loaded;
        busy = true;
        render("Guardando…");
        io.execute(() -> {
            CustomRemoteStore.SaveStatus write;
            try {
                write = store.save(previous, previous.library.addRemote(name, count));
            } catch (IllegalArgumentException invalid) {
                runOnUiThread(() -> applyResult(previous, invalid.getMessage()));
                return;
            }
            final String feedback;
            if (write == CustomRemoteStore.SaveStatus.SAVED) feedback = "Mando guardado.";
            else if (write == CustomRemoteStore.SaveStatus.STALE) feedback = "La biblioteca cambió. Comprueba los mandos antes de volver a guardar.";
            else feedback = "No se pudo confirmar el guardado. Comprueba la biblioteca antes de reintentar.";
            CustomRemoteStore.State read = store.load();
            runOnUiThread(() -> applyResult(read, feedback));
        });
    }

    private void render(String note) {
        boolean available = loaded != null && loaded.library != null;
        add.setEnabled(!busy && available);
        reload.setEnabled(!busy);
        String problem = loaded == null ? "" : loaded.status == CustomRemoteStore.LoadStatus.INVALID
                ? " La biblioteca no es válida; no se sobrescribirá."
                : loaded.status == CustomRemoteStore.LoadStatus.IO_ERROR
                ? " No se ha podido leer la biblioteca; no se sobrescribirá." : "";
        status.setText((note + problem).trim());
        items.removeAllViews();
        if (!available) return;
        if (loaded.library.remotes.isEmpty()) label(items, "Aún no hay mandos guardados.");
        for (CustomRemoteLibrary.Remote remote : loaded.library.remotes) {
            label(items, remote.name + " (" + remote.buttons.size() + " botones)");
            for (CustomRemoteLibrary.Button key : remote.buttons)
                label(items, "  " + key.name + (key.signal == null ? " · Sin señal" : " · Señal guardada"));
        }
    }

    private TextView label(LinearLayout parent, String value) {
        TextView view = new TextView(this);
        view.setText(value);
        parent.addView(view);
        return view;
    }
    private Button button(LinearLayout parent, String title, Runnable action) {
        Button view = new Button(this);
        view.setText(title);
        view.setOnClickListener(ignored -> action.run());
        parent.addView(view);
        return view;
    }
    @Override protected void onDestroy() {
        closed = true;
        io.shutdown(); // a save already explicitly confirmed may finish, but no dead UI callback updates.
        super.onDestroy();
    }
}
