package com.prodrums.mobile;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;

/** Kit feito de fotos reais das peças, cada uma com o seu próprio som (assets/photokits/&lt;id&gt;/). */
final class PhotoKit {
    static final class Pad {
        String file, name;
        int slot, order;
        float x, y, w, h, rot, vol, cx, cy, radius, bx0, by0, bx1, by1;
        boolean kick, cymbal, pedal, hat, hatPedal;
        Bitmap bmp;
    }

    /** Proporção da tela de projeto (largura / altura) do fundo e do layout. */
    static final float ASPECT = 2f;

    private static final java.util.HashMap<String, List<Pad>> CACHE = new java.util.HashMap<>();

    static boolean is(int kit) { return Look.ALL[kit].photo; }

    static String id(int kit) { return Look.ALL[kit].id; }

    /** Peças do kit, na ordem de desenho (a última fica por cima). Só o texto; sem imagens. */
    static synchronized List<Pad> pads(Context ctx, String id) throws IOException {
        List<Pad> list = CACHE.get(id);
        if (list != null) return list;
        list = new ArrayList<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(
                ctx.getAssets().open("photokits/" + id + "/layout.txt"), "UTF-8"))) {
            String line;
            while ((line = r.readLine()) != null) {
                if (line.trim().isEmpty()) continue;
                String[] f = line.split("\\|");
                Pad p = new Pad();
                p.file = f[0]; p.name = f[1]; p.slot = Integer.parseInt(f[2]);
                p.x = Float.parseFloat(f[3]); p.y = Float.parseFloat(f[4]);
                p.w = Float.parseFloat(f[5]); p.h = Float.parseFloat(f[6]);
                p.rot = Float.parseFloat(f[7]); p.order = Integer.parseInt(f[8]);
                p.vol = Float.parseFloat(f[9]);
                p.cx = Float.parseFloat(f[10]); p.cy = Float.parseFloat(f[11]); p.radius = Float.parseFloat(f[12]);
                p.kick = f[13].equals("k");
                p.cymbal = f[13].equals("c") || f[13].equals("h");
                p.hat = f[13].equals("h");
                p.hatPedal = f[13].equals("p");
                p.pedal = f[13].equals("k") || f[13].equals("p");
                p.bx0 = Float.parseFloat(f[14]); p.by0 = Float.parseFloat(f[15]);
                p.bx1 = Float.parseFloat(f[16]); p.by1 = Float.parseFloat(f[17]);
                list.add(p);
            }
        }
        CACHE.put(id, list);
        return list;
    }

    private static Context app;

    static void init(Context c) { app = c.getApplicationContext(); }

    /** Peças do kit de fotos de índice kit (precisa de init antes). */
    static List<Pad> pads(int kit) {
        try { return pads(app, id(kit)); } catch (IOException e) { return new ArrayList<>(); }
    }

    static Bitmap decode(Context ctx, String path) {
        try (InputStream in = ctx.getAssets().open(path)) {
            return BitmapFactory.decodeStream(in);
        } catch (IOException e) {
            return null;
        }
    }

    /** Posição do centro do bumbo ou outra peça: pan padrão pela posição na tela. */
    static float defaultPan(Pad p) {
        return Math.max(-.8f, Math.min(.8f, ((p.x + p.w / 2) - .5f) * 1.4f));
    }
}
