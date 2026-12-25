package co.jose.chpdiscoteca;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.drawable.Icon;
import android.media.AudioAttributes;
import android.media.AudioDeviceInfo;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaDescription;
import android.media.MediaMetadata;
import android.media.MediaPlayer;
import android.media.browse.MediaBrowser.MediaItem;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.Process;
import android.os.SystemClock;
import android.service.media.MediaBrowserService;

import org.json.JSONArray;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Pone la música: sigue con la pantalla apagada, sale en el bloqueo, en el timón del carro y en Android Auto. */
public class MusicaService extends MediaBrowserService {

    static final String CANAL = "musica";
    static final String PONER = "co.jose.chpdiscoteca.EMPEZAR", ALTERNAR = "co.jose.chpdiscoteca.ALTERNAR", SIGUE = "co.jose.chpdiscoteca.SIGUE",
            ANTES = "co.jose.chpdiscoteca.ANTES", FUERA = "co.jose.chpdiscoteca.FUERA",
            W_PLAY = "co.jose.chpdiscoteca.W_PLAY", W_SIGUE = "co.jose.chpdiscoteca.W_SIGUE", W_ANTES = "co.jose.chpdiscoteca.W_ANTES";

    public static MusicaService yo;
    public static List<Cancion> cola = new ArrayList<>();
    public static int pos = -1;
    public static String nombreCola = "";
    public static boolean sonando;
    /** Pausada a medias (llamada, audífono desconectado, timón del carro). En la app, el botón la para del todo. */
    public static boolean pausada;
    public static Runnable alCambiar;     // la pantalla se entera de los cambios
    public static long dormirA;           // hora en que se apaga sola; 0 = nunca; -1 = al terminar la canción

    public static int rapidez = 100;      // porcentaje; vuelve a 100 cuando se cierra la app
    public static int pedA = -1, pedB = -1;   // pedazo que se repite, en milisegundos

    final Handler ui = new Handler(Looper.getMainLooper());
    MediaPlayer mp, saliente;
    boolean lista;              // el reproductor ya cargó la canción
    int sesionAudio;
    Efectos efectos;
    MediaSession sesion;
    AudioManager am;
    AudioFocusRequest foco;
    boolean volverTrasLlamada, contada, enPrimerPlano;
    int fallas;
    long cruceDesde, cruceDura;
    Bitmap caratula;
    float base = 1, baseSale = 1;    // volumen de cada reproductor para emparejar los discos
    float gAhora, atenua = 1;        // decibeles que lleva puestos la canción que suena, y si va bajando o entrando

    // ------------------------------------------------ órdenes desde la pantalla

    public static Cancion actual() { return pos >= 0 && pos < cola.size() ? cola.get(pos) : null; }

    public static void tocar(Context c, List<Cancion> l, int desde, String nombre) {
        if (l.isEmpty()) return;
        cola = new ArrayList<>(l);
        pos = Math.max(0, Math.min(desde, l.size() - 1));
        nombreCola = nombre;
        arrancar(c);
    }
    static void arrancar(Context c) {
        Intent i = new Intent(c, MusicaService.class).setAction(PONER);
        try { if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i); } catch (Exception e) { if (yo != null) yo.poner(pos, false); }
    }
    /** El botón Play: inicia, y con otro toque para. */
    public static void play(Context c) {
        if (sonando && yo != null) yo.parar();
        else if (pausada && yo != null) yo.seguir();
        else if (actual() != null) arrancar(c);
    }
    public static int ahora() { MusicaService s = yo; try { return s != null && s.mp != null && s.lista ? s.mp.getCurrentPosition() : 0; } catch (Exception e) { return 0; } }

    // ------------------------------------------------ vida

    @Override
    public void onCreate() {
        super.onCreate();
        yo = this;
        am = (AudioManager) getSystemService(AUDIO_SERVICE);
        sesionAudio = am.generateAudioSessionId();
        efectos = new Efectos(this, sesionAudio);
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel n = new NotificationChannel(CANAL, "Música sonando", NotificationManager.IMPORTANCE_LOW);
            n.setShowBadge(false);
            getSystemService(NotificationManager.class).createNotificationChannel(n);
        }
        sesion = new MediaSession(this, "ChpDiscoteca");
        sesion.setFlags(MediaSession.FLAG_HANDLES_MEDIA_BUTTONS | MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS);
        sesion.setSessionActivity(PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE));
        sesion.setCallback(new Botones());
        setSessionToken(sesion.getSessionToken());
        estado();
        registerReceiver(ruidoso, new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY));
        restaurar(this);
    }

    @Override
    public int onStartCommand(Intent i, int f, int id) {
        String a = i == null ? null : i.getAction();
        if (W_PLAY.equals(a) || W_SIGUE.equals(a) || W_ANTES.equals(a)) { primerPlano(); preparada(() -> { restaurar(this); delWidget(a); }); }
        else if (PONER.equals(a)) { primerPlano(); poner(pos, false); }
        else if (ALTERNAR.equals(a)) { if (sonando) pausar(); else seguir(); }
        else if (SIGUE.equals(a)) siguiente(true);
        else if (ANTES.equals(a)) anterior();
        else if (FUERA.equals(a)) cerrar();
        return START_NOT_STICKY;
    }

    /** Los botones que están en la pantalla del celular. */
    void delWidget(String a) {
        if (cola.isEmpty()) { cola = Biblioteca.alAzar(Biblioteca.todas); pos = 0; nombreCola = "De todo un poco, al azar"; }
        if (cola.isEmpty()) { parar(); return; }
        if (W_SIGUE.equals(a)) siguiente(true);
        else if (W_ANTES.equals(a)) anterior();
        else if (sonando) parar();
        else if (pausada) seguir();
        else poner(pos, false);
    }

    @Override
    public void onDestroy() {
        ui.removeCallbacksAndMessages(null);
        soltar();
        efectos.soltar();
        sesion.release();
        try { unregisterReceiver(ruidoso); } catch (Exception ignored) { }
        sonando = pausada = false;
        yo = null;
        avisar();
        super.onDestroy();
    }

    /** Si se desconecta el parlante o el audífono, no sigue sonando duro por el celular. */
    final BroadcastReceiver ruidoso = new BroadcastReceiver() { @Override public void onReceive(Context c, Intent i) { if (sonando) pausar(); } };

    // ------------------------------------------------ reproducir

    MediaPlayer nuevo(Cancion x) throws Exception {
        MediaPlayer m = new MediaPlayer();
        m.setAudioAttributes(ATR);
        m.setAudioSessionId(sesionAudio);
        m.setWakeMode(getApplicationContext(), PowerManager.PARTIAL_WAKE_LOCK);
        try { m.setDataSource(this, Biblioteca.uri(x)); }
        catch (Exception e) {      // Android le cambió el número a la canción: se busca por su nombre
            try (android.database.Cursor q = getContentResolver().query(android.provider.MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, new String[]{"_id"}, "_data=?", new String[]{x.ruta}, null)) { if (q == null || !q.moveToFirst()) throw e; x.id = q.getLong(0); }
            m.reset(); m.setAudioAttributes(ATR); m.setAudioSessionId(sesionAudio); m.setWakeMode(getApplicationContext(), PowerManager.PARTIAL_WAKE_LOCK);
            m.setDataSource(this, Biblioteca.uri(x));
        }
        aparato(m);
        return m;
    }
    static final AudioAttributes ATR = new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();

    void poner(int p, boolean cruzado) {
        if (cola.isEmpty()) return;
        pos = (p + cola.size()) % cola.size();
        final Cancion x = cola.get(pos);
        if (!pedirFoco()) { parar(); return; }
        soltarSaliente();
        if (cruzado && mp != null && lista) {
            saliente = mp; baseSale = base;
            saliente.setOnCompletionListener(null);
            saliente.setOnErrorListener((m, a, b) -> true);
            mp = null;
        } else soltar();
        lista = false; contada = false; pausada = false; pedA = pedB = -1; atenua = 1;
        final boolean cruza = saliente != null;
        try {
            final MediaPlayer m = nuevo(x);
            mp = m;
            m.setOnPreparedListener(z -> {
                if (mp != m) return;
                lista = true;
                fallas = 0;
                volumen(1);
                if (cruza) { volumen(0); cruceDesde = SystemClock.uptimeMillis(); cruceDura = Datos.num(this, "cruce", 0) * 1000L; }
                m.start();
                correr();
                sonando = true;
                estado(); notificar(); avisar(); latir();
            });
            m.setOnCompletionListener(z -> { if (mp == m) terminada(); });
            m.setOnErrorListener((z, a, b) -> { if (mp == m) fallo(); return true; });
            m.prepareAsync();
        } catch (Exception e) { fallo(); return; }
        sonando = true;
        caratula = null;
        mejorarla(x);
        estado(); datos(x, null); notificar(); avisar(); recordar();
        new Thread(() -> {
            for (int i = 0; i < 2; i++) {
                final Bitmap f = Caratulas.de(this, x, 512);
                ui.post(() -> { if (actual() == x && yo == this) { caratula = f; datos(x, f); notificar(); avisar(); } });
                if (i == 1 || !Caratulas.buscarSola(this, x)) break;
            }
        }).start();
    }

    /** Le pone a la canción su volumen y su mejora. Si no está medida, arranca suave mientras la oye; y va midiendo las tres que siguen. */
    void mejorarla(Cancion x) {
        ui.removeCallbacks(subir);
        Medidas.Una u = Medidas.de(this, x);
        efectos.mejora = u == null ? null : u.bandas;
        gAhora = Medidas.ganancia(this, x);
        nivelar();
        if (!Efectos.mejorando(this) && !Medidas.parejo(this)) return;
        final List<Cancion> sigue = new ArrayList<>();
        for (int i = 1; i <= 3 && i < cola.size(); i++) sigue.add(cola.get((pos + i) % cola.size()));
        final boolean falta = u == null;
        new Thread(() -> {
            Process.setThreadPriority(falta ? Process.THREAD_PRIORITY_DEFAULT : Process.THREAD_PRIORITY_BACKGROUND);
            Medidas.Seguir va = () -> actual() == x && yo == this && (sonando || pausada);
            if (falta) {
                Medidas.Una m = Medidas.medir(this, x, va);
                ui.post(() -> { if (actual() == x && yo == this) { efectos.mejora = m == null ? null : m.bandas; nivelar(); if (m != null) ui.post(subir); avisar(); } });
                Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND);
            }
            for (Cancion s : sigue) { if (!va.si()) return; Medidas.medir(this, s, va); }
        }).start();
    }
    /** Lleva el volumen a su punto despacio, para que no se sienta el brinco. */
    final Runnable subir = new Runnable() {
        @Override public void run() {
            float meta = Medidas.ganancia(MusicaService.this, actual()), d = meta - gAhora;
            if (Math.abs(d) < 0.05f) return;
            gAhora += Math.max(-0.4f, Math.min(0.4f, d));
            nivelar();
            ui.postDelayed(this, 100);
        }
    };
    /** Cuando cambia un ajuste. */
    void reajustar() { ui.removeCallbacks(subir); if (actual() != null && mp != null) mejorarla(actual()); else { efectos.empuje = 0; efectos.aplicar(); } }

    /** Reparte los decibeles: un empuje fijo para todos y a cada disco se le baja lo que le sobra. Así, en la mezcla, cada uno lleva el suyo. */
    void nivelar() {
        float e = !Medidas.parejo(this) || !efectos.puedeSubir() ? 0 : Math.max(6, gAhora);
        efectos.empuje = e;
        efectos.aplicar();
        base = (float) Math.min(1, Math.pow(10, (gAhora - e) / 20));
        volumen(atenua);
    }
    void volumen(float v) { atenua = v; try { if (mp != null) mp.setVolume(v * base, v * base); } catch (Exception ignored) { } }

    /** Más lenta o más rápida, sin cambiar el tono. */
    void correr() {
        try { if (mp != null && lista && (rapidez != 100 || mp.getPlaybackParams().getSpeed() != 1)) mp.setPlaybackParams(new android.media.PlaybackParams().setSpeed(rapidez / 100f).setPitch(1)); } catch (Exception ignored) { }
    }
    static void rapidez(int p) { rapidez = p; if (yo != null) { if (sonando) yo.correr(); yo.estado(); yo.avisar(); } }

    void fallo() {
        fallas++;
        lista = false;
        if (fallas >= Math.min(5, cola.size())) { fallas = 0; parar(); return; }
        ui.postDelayed(() -> { if (sonando) poner(pos + 1, false); }, 300);
    }

    void terminada() {
        if (dormirA == -1) { dormirA = 0; parar(); return; }
        if (pedA >= 0 && pedB > 0) { try { mp.seekTo(pedA); mp.start(); latir(); return; } catch (Exception ignored) { } }
        int r = Datos.num(this, "repetir", 0);
        if (r == 0 && pos + 1 >= cola.size() && nombreCola.startsWith("Parecidas a ") && actual() != null) {      // sigue poniendo del mismo estilo, sin parar
            List<Cancion> mas = Biblioteca.parecidas(actual(), 60);
            mas.removeAll(new java.util.HashSet<>(cola.subList(Math.max(0, cola.size() - 60), cola.size())));
            cola.addAll(mas);
        }
        if (r == 2) poner(pos, false);
        else if (r == 1 || pos + 1 < cola.size()) poner(pos + 1, false);
        else { pos = 0; parar(); }
    }

    void siguiente(boolean toque) { if (!cola.isEmpty()) { fallas = 0; primerPlano(); poner(pos + 1, false); } }
    void anterior() { if (cola.isEmpty()) return; if (ahora() > 4000) ir(0); else { primerPlano(); poner(pos - 1, false); } }
    void ir(int ms) { try { if (mp != null && lista) { mp.seekTo(ms); soltarSaliente(); volumen(1); estado(); avisar(); } } catch (Exception ignored) { } }

    void pausar() {
        try { if (mp != null && lista) mp.pause(); } catch (Exception ignored) { }
        soltarSaliente();
        sonando = false; pausada = mp != null;
        estado(); notificar(); avisar();
        if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_DETACH);
        enPrimerPlano = false;
    }
    void seguir() {
        if (mp == null || !lista) { if (actual() != null) { primerPlano(); poner(pos, false); } return; }
        if (!pedirFoco()) return;
        primerPlano();
        try { volumen(1); mp.start(); correr(); } catch (Exception e) { poner(pos, false); return; }
        sonando = true; pausada = false;
        estado(); notificar(); avisar(); latir();
    }
    /** Para del todo y suelta el reproductor: así no gasta batería. */
    void parar() {
        soltar();
        sonando = pausada = false;
        soltarFoco();
        estado(); avisar();
        stopForeground(true);
        enPrimerPlano = false;
        stopSelf();
    }
    void cerrar() { parar(); dormirA = 0; }

    void soltar() { MediaPlayer m = mp; mp = null; lista = false; if (m != null) try { m.release(); } catch (Exception ignored) { } soltarSaliente(); }
    void soltarSaliente() { MediaPlayer m = saliente; saliente = null; if (m != null) try { m.release(); } catch (Exception ignored) { } }

    /** Mientras suena: mezcla suave, cuenta de oídas y apagado. */
    void latir() { ui.removeCallbacks(pulso); ui.post(pulso); }
    final Runnable pulso = new Runnable() {
        @Override public void run() {
            if (!sonando || mp == null) return;
            long espera = 1000;
            if (lista) try {
                int p = mp.getCurrentPosition(), d = mp.getDuration();
                Cancion x = actual();
                if (!contada && x != null && (p > 30000 || p > d / 2)) { contada = true; Biblioteca.oida(MusicaService.this, x); }
                if (pedB > 0 && p >= pedB - 20) { mp.seekTo(pedA); p = pedA; }
                if (saliente != null) {
                    float t = cruceDura <= 0 ? 1 : Math.min(1, (SystemClock.uptimeMillis() - cruceDesde) / (float) cruceDura);
                    volumen((float) Math.sin(t * Math.PI / 2));
                    float q = baseSale * (float) Math.cos(t * Math.PI / 2);
                    saliente.setVolume(q, q);
                    if (t >= 1) { soltarSaliente(); volumen(1); }
                    espera = 60;
                } else {
                    int cr = Datos.num(MusicaService.this, "cruce", 0) * 1000, r = Datos.num(MusicaService.this, "repetir", 0);
                    if (cr > 0 && pedB <= 0 && d > cr * 4 && d - p <= cr && d - p > 400 && r != 2 && dormirA != -1 && (r == 1 || pos + 1 < cola.size())) { poner(pos + 1, true); return; }
                    if (cr > 0 && d - p < cr + 2000) espera = 200;
                }
                if (pedB > 0) espera = Math.max(30, Math.min(espera, (long) ((pedB - p) * 100L / rapidez)));
                if (dormirA > 0) {
                    long falta = dormirA - System.currentTimeMillis();
                    if (falta <= 0) { dormirA = 0; volumen(1); parar(); return; }
                    if (falta < 20000) { float v = Math.max(0.03f, falta / 20000f); volumen(v); espera = 200; }   // se va bajando solita
                }
            } catch (Exception ignored) { }
            ui.postDelayed(this, espera);
        }
    };

    // ------------------------------------------------ compartir el sonido con llamadas y otras apps

    final AudioManager.OnAudioFocusChangeListener oidoFoco = g -> {
        if (g == AudioManager.AUDIOFOCUS_LOSS) { volverTrasLlamada = false; if (sonando) pausar(); }
        else if (g == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) { if (sonando) { volverTrasLlamada = true; pausar(); } }
        else if (g == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK) { volumen(0.25f); }
        else if (g == AudioManager.AUDIOFOCUS_GAIN) { volumen(1); if (volverTrasLlamada) { volverTrasLlamada = false; seguir(); } }
    };
    @SuppressWarnings("deprecation")
    boolean pedirFoco() {
        if (Build.VERSION.SDK_INT >= 26) {
            if (foco == null) foco = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(ATR).setOnAudioFocusChangeListener(oidoFoco, ui).build();
            return am.requestAudioFocus(foco) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
        }
        return am.requestAudioFocus(oidoFoco, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
    }
    @SuppressWarnings("deprecation")
    void soltarFoco() { if (Build.VERSION.SDK_INT >= 26) { if (foco != null) am.abandonAudioFocusRequest(foco); } else am.abandonAudioFocus(oidoFoco); }

    /** Por cuál parlante suena, entre los que ya están conectados. 0 = el que escoja el celular. */
    static int salida;
    void aparato(MediaPlayer m) {
        if (Build.VERSION.SDK_INT < 28 || m == null) return;
        AudioDeviceInfo a = null;
        if (salida != 0) for (AudioDeviceInfo d : am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) if (d.getId() == salida) a = d;
        try { m.setPreferredDevice(a); } catch (Exception ignored) { }
    }
    static void salirPor(int id) { salida = id; if (yo != null) yo.aparato(yo.mp); }

    // ------------------------------------------------ aviso, pantalla de bloqueo y carro

    void avisar() { Widget.pintar(this, caratula); if (alCambiar != null) ui.post(() -> { Runnable r = alCambiar; if (r != null) r.run(); }); }

    void estado() {
        long ac = PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_PLAY_PAUSE | PlaybackState.ACTION_STOP | PlaybackState.ACTION_SKIP_TO_NEXT
                | PlaybackState.ACTION_SKIP_TO_PREVIOUS | PlaybackState.ACTION_SEEK_TO | PlaybackState.ACTION_PLAY_FROM_MEDIA_ID | PlaybackState.ACTION_PLAY_FROM_SEARCH;
        PlaybackState.Builder b = new PlaybackState.Builder().setActions(ac)
                .setState(sonando ? PlaybackState.STATE_PLAYING : pausada ? PlaybackState.STATE_PAUSED : PlaybackState.STATE_STOPPED, ahora(), sonando ? rapidez / 100f : 0);
        b.addCustomAction("azar", "Al azar", R.drawable.ic_azar).addCustomAction("favorita", "Favorita", R.drawable.ic_favorita);
        sesion.setPlaybackState(b.build());
        sesion.setActive(sonando || pausada);
    }
    void datos(Cancion x, Bitmap b) {
        MediaMetadata.Builder m = new MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, x.titulo).putString(MediaMetadata.METADATA_KEY_ARTIST, x.quien())
                .putString(MediaMetadata.METADATA_KEY_ALBUM, x.album).putString(MediaMetadata.METADATA_KEY_GENRE, x.ritmo).putLong(MediaMetadata.METADATA_KEY_DURATION, x.duracion);
        if (b != null) m.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, b);
        sesion.setMetadata(m.build());
    }
    PendingIntent orden(String a) { return PendingIntent.getService(this, a.hashCode(), new Intent(this, MusicaService.class).setAction(a), PendingIntent.FLAG_IMMUTABLE); }
    Notification.Action accion(int ic, String t, String a) { return new Notification.Action.Builder(Icon.createWithResource(this, ic), t, orden(a)).build(); }

    @SuppressWarnings("deprecation")
    Notification nota() {
        Cancion x = actual();
        Notification.Builder n = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CANAL) : new Notification.Builder(this);
        n.setSmallIcon(R.drawable.ic_ritmo).setContentTitle(x == null ? "ChpDiscoteca" : x.titulo).setContentText(x == null ? "" : x.quien()).setVisibility(Notification.VISIBILITY_PUBLIC)
                .setContentIntent(PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE)).setDeleteIntent(orden(FUERA)).setOngoing(sonando).setShowWhen(false);
        if (caratula != null) n.setLargeIcon(caratula);
        n.addAction(accion(R.drawable.ic_anterior, "Anterior", ANTES)).addAction(accion(sonando ? R.drawable.ic_stop : R.drawable.ic_play, sonando ? "Parar" : "Play", ALTERNAR))
                .addAction(accion(R.drawable.ic_siguiente, "Siguiente", SIGUE)).addAction(accion(R.drawable.ic_cerrar, "Cerrar", FUERA));
        n.setStyle(new Notification.MediaStyle().setMediaSession(sesion.getSessionToken()).setShowActionsInCompactView(0, 1, 2));
        return n.build();
    }
    void primerPlano() {
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(7, nota(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK); else startForeground(7, nota());
            enPrimerPlano = true;
        } catch (Exception ignored) { }
    }
    void notificar() {
        if (sonando && !enPrimerPlano) {
            try { startService(new Intent(this, MusicaService.class)); } catch (Exception ignored) { }
            primerPlano();
        }
        if (sonando || pausada) try { getSystemService(NotificationManager.class).notify(7, nota()); } catch (Exception ignored) { }
    }

    class Botones extends MediaSession.Callback {
        @Override public void onPlay() { seguir(); }
        @Override public void onPause() { pausar(); }
        @Override public void onStop() { parar(); }
        @Override public void onSkipToNext() { siguiente(true); }
        @Override public void onSkipToPrevious() { anterior(); }
        @Override public void onSeekTo(long p) { ir((int) p); }
        @Override public void onCustomAction(String a, Bundle e) {
            Cancion x = actual();
            if ("azar".equals(a)) mezclar();
            else if ("favorita".equals(a) && x != null) { Biblioteca.favorita(MusicaService.this, x); avisar(); }
        }
        @Override public void onPlayFromMediaId(String id, Bundle e) {
            preparada(() -> {
                String[] p = id.split("\\|", 3);
                List<Cancion> l = del(p[0], p.length > 1 ? p[1] : "");
                int d = 0;
                if (p.length > 2) { for (int i = 0; i < l.size(); i++) if (String.valueOf(l.get(i).id).equals(p[2])) d = i; } else l = Biblioteca.alAzar(l);
                if (!l.isEmpty()) tocar(MusicaService.this, l, d, p.length > 1 && !p[1].isEmpty() ? p[1] : "De todo un poco");
            });
        }
        @Override public void onPlayFromSearch(String q, Bundle e) {
            preparada(() -> {
                List<Cancion> l = q == null || q.trim().isEmpty() ? Biblioteca.todas : Ritmos.pedir(Biblioteca.todas, q);
                if (!l.isEmpty()) tocar(MusicaService.this, Biblioteca.alAzar(l), 0, q == null || q.isEmpty() ? "De todo un poco" : q);
            });
        }
    }

    static void parecidas(Context c, Cancion x) {
        List<Cancion> l = Biblioteca.parecidas(x, 60);
        l.add(0, x);
        if (actual() == x && (sonando || pausada)) { cola = l; pos = 0; nombreCola = "Parecidas a " + x.titulo; if (yo != null) { yo.recordar(); yo.avisar(); } }
        else tocar(c, l, 0, "Parecidas a " + x.titulo);
    }

    /** Revuelve lo que falta de la lista, sin cortar la que suena. */
    void mezclar() {
        Cancion x = actual();
        if (x == null) return;
        List<Cancion> l = new ArrayList<>(cola);
        l.remove(pos);
        l = Biblioteca.alAzar(l);
        l.add(0, x);
        cola = l; pos = 0;
        recordar(); avisar();
    }

    void preparada(Runnable r) {
        if (Biblioteca.cargada) { r.run(); return; }
        new Thread(() -> { Context c = getApplicationContext(); if (!Biblioteca.abrir(c)) Biblioteca.actualizar(c); Medidas.abrir(c); ui.post(r); }).start();
    }

    static List<Cancion> del(String tipo, String v) {
        List<Cancion> l;
        switch (tipo) {
            case "ritmo": l = Biblioteca.ritmos().get(v); break;
            case "familia": l = Biblioteca.familias().get(v); break;
            case "cantante": l = Biblioteca.grupos(Cancion::quien).get(v); break;
            case "epoca": l = Biblioteca.epocas().get(v); break;
            case "lista": l = Biblioteca.lista(v); break;
            case "favoritas": l = Biblioteca.favoritas(); break;
            case "hacerato": l = Biblioteca.haceRato(); break;
            case "nunca": l = Biblioteca.nuncaOidas(); break;
            case "hora": l = Biblioteca.deEstaHora(); break;
            case "cinco": l = Biblioteca.cincoEstrellas(); break;
            case "sorpresa": l = Biblioteca.sorprendame(); break;
            default: l = Biblioteca.todas;
        }
        return l == null ? new ArrayList<>() : l;
    }

    // ------------------------------------------------ lo que se ve en la pantalla del carro

    @Override
    public BrowserRoot onGetRoot(String paquete, int uid, Bundle e) {
        boolean bien = uid == Process.myUid() || uid == Process.SYSTEM_UID || paquete.startsWith("co.jose.") || paquete.equals("com.google.android.projection.gearhead")
                || paquete.equals("com.google.android.googlequicksearchbox") || paquete.equals("com.google.android.carassistant") || paquete.equals("com.android.bluetooth") || paquete.equals("com.example.android.mediacontroller");
        try { bien |= getPackageManager().checkPermission(android.Manifest.permission.MEDIA_CONTENT_CONTROL, paquete) == PackageManager.PERMISSION_GRANTED; } catch (Exception ignored) { }
        return bien ? new BrowserRoot("raiz", null) : null;
    }

    @Override
    public void onLoadChildren(String id, Result<List<MediaItem>> res) {
        res.detach();
        preparada(() -> {
            List<MediaItem> l = new ArrayList<>();
            if (id.equals("raiz")) {
                l.add(rama("ver_familia", "Ármeme una lista", R.drawable.ic_azar));
                l.add(rama("ver_ritmo", "Ritmo", R.drawable.ic_ritmo));
                l.add(rama("ver_cantante", "Cantante", R.drawable.ic_cantante));
                l.add(rama("ver_lista", "Mis listas", R.drawable.ic_lista));
            } else if (id.equals("ver_familia")) for (Map.Entry<String, List<Cancion>> g : Biblioteca.familias().entrySet()) l.add(hoja("familia|" + g.getKey(), g.getKey(), cuantas(g.getValue().size())));
            else if (id.equals("ver_ritmo")) for (Map.Entry<String, List<Cancion>> g : Biblioteca.ritmos().entrySet()) l.add(rama2("ritmo|" + g.getKey(), g.getKey(), g.getValue().size()));
            else if (id.equals("ver_cantante")) for (Map.Entry<String, List<Cancion>> g : Biblioteca.grupos(Cancion::quien).entrySet()) l.add(rama2("cantante|" + g.getKey(), g.getKey(), g.getValue().size()));
            else if (id.equals("ver_lista")) {
                l.add(hoja("favoritas", "Mis favoritas", cuantas(Biblioteca.favoritas().size())));
                l.add(hoja("sorpresa", "Sorpréndame", "de todo un poco"));
                l.add(hoja("hora", "De esta hora", Biblioteca.PARTES[Biblioteca.parte()]));
                for (String n : Biblioteca.nombresListas()) l.add(rama2("lista|" + n, n, Biblioteca.lista(n).size()));
            } else {
                String[] p = id.split("\\|", 2);
                l.add(hoja(id, "Todas al azar", ""));
                int k = 0;
                for (Cancion c : del(p[0], p.length > 1 ? p[1] : "")) { if (k++ > 300) break; l.add(hoja(id + "|" + c.id, c.titulo, c.quien())); }
            }
            res.sendResult(l);
        });
    }
    static String cuantas(int n) { return n == 1 ? "1 canción" : n + " canciones"; }
    MediaItem rama(String id, String t, int ic) {
        return new MediaItem(new MediaDescription.Builder().setMediaId(id).setTitle(t).setIconUri(android.net.Uri.parse("android.resource://" + getPackageName() + "/" + ic)).build(), MediaItem.FLAG_BROWSABLE);
    }
    MediaItem rama2(String id, String t, int n) { return new MediaItem(new MediaDescription.Builder().setMediaId(id).setTitle(t).setSubtitle(cuantas(n)).build(), MediaItem.FLAG_BROWSABLE); }
    MediaItem hoja(String id, String t, String s) { return new MediaItem(new MediaDescription.Builder().setMediaId(id).setTitle(t).setSubtitle(s).build(), MediaItem.FLAG_PLAYABLE); }

    // ------------------------------------------------ recordar en qué iba

    void recordar() { guardarCola(this); }
    static void guardarCola(Context c) {
        JSONArray a = new JSONArray();
        for (int i = 0; i < Math.min(cola.size(), 1000); i++) a.put(cola.get(i).ruta);
        Datos.prefs(c).edit().putString("cola", a.toString()).putInt("cola_pos", pos).putString("cola_nombre", nombreCola).apply();
    }
    static void restaurar(Context c) {
        if (!cola.isEmpty() || !Biblioteca.cargada) return;
        try {
            java.util.HashMap<String, Cancion> por = new java.util.HashMap<>();
            for (Cancion x : Biblioteca.todas) por.put(x.ruta, x);
            JSONArray a = new JSONArray(Datos.leer(c, "cola"));
            int p = Datos.num(c, "cola_pos", 0);
            List<Cancion> l = new ArrayList<>();
            int q = 0;
            for (int i = 0; i < a.length(); i++) { Cancion x = por.get(a.optString(i)); if (i == p) q = l.size(); if (x != null) l.add(x); }
            if (!l.isEmpty()) { cola = l; pos = Math.min(q, l.size() - 1); nombreCola = Datos.leer(c, "cola_nombre"); }
        } catch (Exception ignored) { }
    }
}
