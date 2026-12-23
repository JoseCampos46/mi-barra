package co.jose.chpcormus;

import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;

import java.io.File;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.ShortBuffer;

/** Lee un M4A de a poquitos mientras suena (sin cargarlo todo en la memoria) y salta al punto exacto. */
final class PistaViva {
    final MediaExtractor ex = new MediaExtractor(); MediaCodec dec; final MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
    int canales = 2; boolean finEnt, fin; short[] cola = new short[0]; int ini = 0, queda = 0;   // en muestras sueltas (l,r,l,r…)
    long meta;   // desde qué cuadro sirve lo que salga

    PistaViva(File f, long cuadro) throws Exception {
        ex.setDataSource(f.getAbsolutePath()); ex.selectTrack(0);
        MediaFormat m = ex.getTrackFormat(0); canales = m.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
        dec = MediaCodec.createDecoderByType(m.getString(MediaFormat.KEY_MIME)); dec.configure(m, null, null, 0); dec.start();
        meta = cuadro;
        // se arranca un poquito antes para que el sonido entre limpio, y se bota lo que sobra
        ex.seekTo(Math.max(0, cuadro * 1000000L / 44100 - 60000), MediaExtractor.SEEK_TO_PREVIOUS_SYNC);
    }

    /** Llena k cuadros estéreo sumando con volumen (va de g0 a g1 suavemente). Devuelve cuántos había. */
    int sumar(float[] o, int k, float g0, float g1) {
        int hechos = 0;
        while (hechos < k) {
            if (queda == 0 && !llenar()) break;
            int c = Math.min(k - hechos, queda / 2);
            for (int i = 0; i < c; i++) {
                float g = g0 + (g1 - g0) * (hechos + i) / k;
                o[2 * (hechos + i)] += cola[ini + 2 * i] * g; o[2 * (hechos + i) + 1] += cola[ini + 2 * i + 1] * g;
            }
            ini += 2 * c; queda -= 2 * c; hechos += c;
        }
        return hechos;
    }

    boolean llenar() {
        while (!fin) {
            if (!finEnt) {
                int ib = dec.dequeueInputBuffer(2000);
                if (ib >= 0) {
                    int k = ex.readSampleData(dec.getInputBuffer(ib), 0);
                    if (k < 0) { dec.queueInputBuffer(ib, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); finEnt = true; }
                    else { dec.queueInputBuffer(ib, 0, k, ex.getSampleTime(), 0); ex.advance(); }
                }
            }
            int ob = dec.dequeueOutputBuffer(info, 5000);
            if (ob == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) { MediaFormat f = dec.getOutputFormat(); if (f.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) canales = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT); }
            else if (ob >= 0) {
                if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) fin = true;
                int cuadros = 0;
                if (info.size > 0) {
                    ByteBuffer b = dec.getOutputBuffer(ob); b.position(info.offset); b.limit(info.offset + info.size);
                    ShortBuffer s = b.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer(); cuadros = s.remaining() / canales;
                    if (cola.length < cuadros * 2) cola = new short[cuadros * 2];
                    for (int i = 0; i < cuadros; i++) { short l = s.get(), r = canales > 1 ? s.get() : l; for (int q = 2; q < canales; q++) s.get(); cola[2 * i] = l; cola[2 * i + 1] = r; }
                }
                dec.releaseOutputBuffer(ob, false);
                if (cuadros > 0) {
                    long aqui = Math.round(info.presentationTimeUs * 44100 / 1e6); int botar = (int) Math.max(0, Math.min(cuadros, meta - aqui));
                    if (botar < cuadros) { meta = 0; ini = botar * 2; queda = (cuadros - botar) * 2; return true; }
                }
            }
        }
        return false;
    }

    void cerrar() { try { dec.stop(); } catch (Exception ignored) { } try { dec.release(); } catch (Exception ignored) { } ex.release(); }
}
