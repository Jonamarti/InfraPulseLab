package com.jonamarti.infrapulselab;

import android.content.Context;
import android.util.AtomicFile;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;

/** Android-only bridge. Library persistence is independent of the legacy preferences. */
final class AndroidCustomRemoteFile implements CustomRemoteFileBlob.AtomicAccess {
    private static final String NAME = "custom-remotes-v1.bin";
    private final File directory;
    private final AtomicFile file;

    AndroidCustomRemoteFile(Context context) {
        directory = context.getFilesDir();
        file = new AtomicFile(new File(directory, NAME));
    }

    @Override public InputStream openExisting() throws IOException {
        try {
            return file.openRead();
        } catch (FileNotFoundException missingMaybe) {
            String[] names = directory.list();
            if (names == null) throw missingMaybe;
            for (String name : names)
                if (NAME.equals(name) || (NAME + ".new").equals(name) || (NAME + ".bak").equals(name))
                    throw missingMaybe;
            return null;
        }
    }

    @Override public void replace(byte[] bytes) throws IOException {
        FileOutputStream out = file.startWrite();
        try {
            out.write(bytes);
            // Surface sync problems as a failed staged write before calling finishWrite.
            out.getFD().sync();
        } catch (IOException | RuntimeException error) {
            file.failWrite(out);
            throw error;
        }
        file.finishWrite(out);
    }
}
