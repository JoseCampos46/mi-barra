package co.jose.miinventor;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * v8.9 · ▶ Aprender: videos hechos por Claude, dentro de la app.
 * Muy livianos (se dibujan, no pesan nada), sin sonido, lentos (10 segundos por paso),
 * con lo importante titilando, como alguien explicando por señas. Él escoge qué video ver.
 */
final class Aprender {

    private Aprender() { }

    /** Un paso del video: el letrero de abajo y el dibujo. */
    interface Escena { void dibujar(Lienzo l, boolean on); }

    static final class Paso {
        final String texto; final Escena e;
        Paso(String t, Escena e) { texto = t; this.e = e; }
    }

    static final class Video {
        final String titulo; final Paso[] pasos;
        Video(String t, Paso... p) { titulo = t; pasos = p; }
    }

    static final int PASO_MS = 10000;

    // ------------------------------------------------------------------
    //  los videos (se agregan en cada tanda)
    // ------------------------------------------------------------------

    static Video[] videos() {
        return new Video[]{
                // v10
                new Video("Plano: traer un perfil y ponerle el vidrio a 0,2",
                        new Paso("1. Toque INSERT y escriba la referencia, o solo el número", (l, on) -> { l.rect(60, 130, 300, 250, Lienzo.BLANCO); l.comando("INSERT PX-101", ""); l.boton("INSERT", 180, 380, on); }),
                        new Paso("2. Toque dónde va. Con Vidrio pone el vidrio al lado", (l, on) -> { l.rect(60, 120, 130, 320, Lienzo.BLANCO); if (on) l.rect(210, 130, 235, 320, Lienzo.AZUL); l.dedo(222, 340); }),
                        new Paso("3. Separar: toque el vidrio y después el perfil", (l, on) -> { l.rect(60, 120, 130, 320, Lienzo.BLANCO); l.rect(210, 130, 235, 320, Lienzo.AZUL); if (on) l.linea(210, 130, 210, 320, Lienzo.AZUL, 6); l.dedo(210, 230); }),
                        new Paso("4. Escriba 0,2 y ENTER. Queda pegado y amarrado", (l, on) -> { l.rect(60, 120, 130, 320, Lienzo.BLANCO); l.rect(134, 130, 159, 320, Lienzo.AZUL); if (on) l.texto("0,2", 170, 220, Lienzo.SUAVE, 18); l.comando("Separar", "0,2"); })),
                new Video("Plano: cambiar una medida o quitar un amarre",
                        new Paso("1. Toque la pieza: sale el cuadro con sus medidas y amarres", (l, on) -> { l.rect(130, 110, 170, 240, on ? Lienzo.AZUL : Lienzo.BLANCO); l.texto("Espesor   6", 110, 300, Lienzo.SUAVE, 18); l.texto("Largo   150", 110, 330, Lienzo.SUAVE, 18); l.dedo(150, 200); }),
                        new Paso("2. Toque la medida y escriba la nueva", (l, on) -> { l.rect(130, 110, 165, 240, Lienzo.BLANCO); if (on) l.texto("Espesor   5", 110, 300, Lienzo.AZUL, 18); l.comando("Espesor · ahora 6", "5"); }),
                        new Paso("3. La ✕ quita ese amarre. La pieza queda donde está", (l, on) -> { l.rect(130, 110, 165, 240, Lienzo.BLANCO); l.texto("Separada de PX-101   0,2", 60, 300, Lienzo.SUAVE, 16); if (on) l.texto("✕", 310, 300, Lienzo.AZUL, 22); l.dedo(315, 330); })),
                // v9.8
                new Video("Tuberías encima del plano de la casa (House)",
                        new Paso("1. En House toque 🚰 Tuberías y escoja el sistema (agua fría, desagüe, eléctrica…)", (l, on) -> {
                            l.rect(40, 120, 320, 340, Lienzo.BLANCO);
                            l.boton("🚰 Tuberías", 180, 380, on);
                        }),
                        new Paso("2. 📍 Salida: escoja (lavamanos, toma…) y toque dónde va", (l, on) -> {
                            l.rect(40, 120, 320, 340, Lienzo.BLANCO);
                            if (on) l.anillo(280, 160, 9, Lienzo.AZUL);
                            l.texto("Lavamanos", 250, 150, Lienzo.SUAVE, 12);
                            l.dedo(280, 200);
                        }),
                        new Paso("3. Arrastre el dedo: el tubo sale recto; cada arrastre sigue desde la punta", (l, on) -> {
                            l.rect(40, 120, 320, 340, Lienzo.BLANCO);
                            l.anillo(280, 160, 9, Lienzo.AZUL);
                            l.linea(60, 320, 280, 320, Lienzo.AZUL, 4);
                            if (on) l.linea(280, 320, 280, 160, Lienzo.AZUL, 4);
                            l.dedo(280, on ? 200 : 360);
                        }),
                        new Paso("4. 🧾 Materiales: tubos, codos y lo de cada salida. Dos dedos = correr la hoja", (l, on) -> {
                            l.rect(40, 120, 320, 340, Lienzo.BLANCO);
                            l.linea(60, 320, 280, 320, Lienzo.AZUL, 4);
                            l.linea(280, 320, 280, 160, Lienzo.AZUL, 4);
                            l.boton("🧾 Materiales", 180, 380, on);
                        })),
                // v9.7
                new Video("COPY y MOVE como AutoCAD (agarrar y arrastrar)",
                        new Paso("1. Toque COPY (o MOVE). Sale el cuadrito", (l, on) -> {
                            l.linea(60, 300, 200, 300, Lienzo.BLANCO, 3);
                            l.comando("COPY · ponga el cuadrito sobre el objeto", "");
                            l.rect(180, 170, 200, 190, on ? Lienzo.VERDE : Lienzo.SUAVE);
                            l.dedo(190, 250);
                        }),
                        new Paso("2. Ponga el cuadrito sobre la línea y espere el temblorcito: la agarró", (l, on) -> {
                            l.linea(60, 300, 200, 300, on ? Lienzo.NARANJA : Lienzo.BLANCO, on ? 4 : 3);
                            l.rect(120, 290, 140, 310, Lienzo.VERDE);
                            l.dedo(130, 370);
                        }),
                        new Paso("3. Sin soltar, arrastre: la copia sigue al dedo. Suelte donde va", (l, on) -> {
                            l.linea(60, 300, 200, 300, Lienzo.BLANCO, 3);
                            float dy = on ? 120 : 60;
                            l.linea(60, 300 - dy, 200, 300 - dy, Lienzo.NARANJA, 3);
                            l.punteada(130, 300, 130, 300 - dy);
                            l.dedo(130, 370 - dy);
                        }),
                        new Paso("4. Vuelve el cuadrito para la siguiente. ESC termina", (l, on) -> {
                            l.linea(60, 300, 200, 300, Lienzo.BLANCO, 3);
                            l.linea(60, 180, 200, 180, Lienzo.BLANCO, 3);
                            l.rect(240, 230, 260, 250, on ? Lienzo.VERDE : Lienzo.SUAVE);
                            l.tecla("ESC", 250, 380, on);
                        })),
                new Video("Largo y ángulo de cada línea (5000 ∠90°)",
                        new Paso("1. Cada línea muestra su largo y su ángulo", (l, on) -> {
                            l.linea(160, 340, 160, 120, Lienzo.BLANCO, 3);
                            l.texto("5000", 120, 230, Lienzo.SUAVE, 15);
                            l.texto("∠90°", 120, 252, on ? Lienzo.NARANJA : Lienzo.SUAVE, 15);
                        }),
                        new Paso("2. Toque el 5000 y cambia el largo; toque el ∠90° y cambia el ángulo", (l, on) -> {
                            l.linea(160, 340, 160, 120, Lienzo.BLANCO, 3);
                            l.rect(70, 238, 170, 270, Lienzo.NARANJA);
                            l.texto("80" + (on ? "|" : ""), 85, 262, Lienzo.BLANCO, 18);
                            l.dedo(120, 290);
                        }),
                        new Paso("3. 0° derecha, 90° arriba, desde la punta donde empezó (como AutoCAD)", (l, on) -> {
                            l.linea(160, 340, 198, 123, on ? Lienzo.VERDE : Lienzo.BLANCO, 3);
                            l.punteada(160, 340, 300, 340);
                            l.texto("0°", 300, 330, Lienzo.SUAVE, 13);
                            l.texto("∠80°", 200, 250, Lienzo.BLANCO, 15);
                        })),
                new Video("OTRACK: alinearse con una punta",
                        new Paso("1. Pase el cuadrito cerca de una punta: sale una crucecita verde", (l, on) -> {
                            l.linea(60, 300, 200, 300, Lienzo.BLANCO, 3);
                            l.mira(200, 300);
                            if (on) l.texto("+", 194, 306, Lienzo.VERDE, 20);
                        }),
                        new Paso("2. Córrase hacia arriba: sale la línea punteada vertical de esa punta", (l, on) -> {
                            l.linea(60, 300, 200, 300, Lienzo.BLANCO, 3);
                            l.texto("+", 194, 306, Lienzo.VERDE, 20);
                            if (on) l.punteada(200, 300, 200, 120);
                            l.mira(200, 150);
                        }),
                        new Paso("3. Toque ahí: el punto queda justo encima. Se prende o apaga en Ayudas ▾", (l, on) -> {
                            l.linea(60, 300, 200, 300, Lienzo.BLANCO, 3);
                            l.linea(60, 150, 200, 150, on ? Lienzo.VERDE : Lienzo.BLANCO, 3);
                            l.punteada(200, 300, 200, 150);
                        })),
                new Video("OFFSET, TRIM y EXTEND",
                        new Paso("1. OFFSET: escriba la distancia, toque la línea y toque hacia qué lado", (l, on) -> {
                            l.linea(60, 300, 260, 300, Lienzo.BLANCO, 3);
                            if (on) l.linea(60, 240, 260, 240, Lienzo.NARANJA, 3);
                            l.texto("50", 270, 275, Lienzo.SUAVE, 14);
                        }),
                        new Paso("2. TRIM: toque el pedazo que sobra después del cruce y se corta", (l, on) -> {
                            l.linea(160, 120, 160, 340, Lienzo.BLANCO, 3);
                            l.linea(60, 230, on ? 160 : 260, 230, Lienzo.BLANCO, 3);
                            if (!on) l.rect(200, 220, 220, 240, Lienzo.VERDE);
                        }),
                        new Paso("3. EXTEND: toque cerca de la punta y la línea se alarga hasta la otra", (l, on) -> {
                            l.linea(260, 120, 260, 340, Lienzo.BLANCO, 3);
                            l.linea(60, 230, on ? 260 : 180, 230, on ? Lienzo.VERDE : Lienzo.BLANCO, 3);
                        })),
                new Video("Cambiar una medida de una vez (200 → 180)",
                        new Paso("1. Toque la línea o su número (aquí, 200). Ahí mismo sale el cajetín", (l, on) -> {
                            l.linea(60, 300, 200, 160, Lienzo.BLANCO, 3);
                            l.linea(200, 160, 310, 250, Lienzo.BLANCO, 3);
                            l.rect(80, 150, 180, 195, on ? Lienzo.NARANJA : Lienzo.SUAVE);
                            l.texto("Largo", 100, 166, Lienzo.SUAVE, 12);
                            l.texto("200" + (on ? "|" : ""), 115, 188, Lienzo.BLANCO, 18);
                            l.dedo(140, 250);
                        }),
                        new Paso("2. Escriba 180 y ENTER. No pregunta nada más", (l, on) -> {
                            l.linea(60, 300, 200, 160, Lienzo.NARANJA, 4);
                            l.linea(200, 160, 310, 250, Lienzo.BLANCO, 3);
                            l.rect(80, 150, 180, 195, Lienzo.NARANJA);
                            l.texto("180" + (on ? "|" : ""), 115, 188, Lienzo.BLANCO, 18);
                            l.tecla("ENTER", 250, 380, on);
                        }),
                        new Paso("3. La punta del 0,0 se queda quieta; la otra se acorta", (l, on) -> {
                            l.linea(60, 300, 186, 174, Lienzo.VERDE, 4);
                            l.linea(186, 174, 310, 250, on ? Lienzo.VERDE : Lienzo.BLANCO, 3);
                            l.texto("180", 108, 232, Lienzo.BLANCO, 16);
                            if (on) l.anillo(186, 174, 14, Lienzo.VERDE);
                        })),
                new Video("Ayudas ▾ (los imanes)",
                        new Paso("1. Abajo toque «Ayudas ▾»", (l, on) -> {
                            l.boton("Dibujar ▾", 20, 330, false);
                            l.boton("Modificar ▾", 110, 330, false);
                            l.boton("Cotas ▾", 200, 330, false);
                            l.boton("Ayudas ▾", 280, 330, on);
                            l.dedo(315, 360);
                        }),
                        new Paso("2. Toque la ayuda para prenderla o apagarla (✔ = prendida)", (l, on) -> {
                            String[] n = {"END · punta", "MID · mitad", "CEN · centro", "QUA · cuadrante", "0,0 · origen", "ORTHO · recto"};
                            for (int i = 0; i < n.length; i++)
                                l.casilla(n[i], 60, 90 + i * 40, i < 5 || (i == 5 && on), i == 5 && on);
                        }),
                        new Paso("3. Al dibujar, el cuadrito verde agarra la punta: queda exacto", (l, on) -> {
                            l.linea(60, 280, 240, 140, Lienzo.BLANCO, 3);
                            if (on) l.marcaEnd(240, 140);
                            l.mira(240, 140);
                            l.dedo(240, 210);
                        })),
                new Video("ESC: soltar el comando",
                        new Paso("1. Está dibujando una línea y ya no quiere seguir", (l, on) -> {
                            l.linea(60, 280, 200, 160, Lienzo.BLANCO, 3);
                            l.punteada(200, 160, 300, on ? 230 : 210);
                            l.comando("LINE · ¿Siguiente punto?", "»");
                        }),
                        new Paso("2. Toque ESC (abajo o en el teclado)", (l, on) -> {
                            l.linea(60, 280, 200, 160, Lienzo.BLANCO, 3);
                            l.tecla("ESC", 150, 360, on);
                            l.dedo(185, 395);
                        }),
                        new Paso("3. El comando se suelta. Lo que ya dibujó se queda", (l, on) -> {
                            l.linea(60, 280, 200, 160, on ? Lienzo.VERDE : Lienzo.BLANCO, 3);
                            l.comando("Comando: escoja Dibujar ▾", "»");
                        })),
                new Video("Empezar en el 0,0",
                        new Paso("1. Cuando pide un punto, el 0,0 titila en naranja", (l, on) -> {
                            l.origen(90, 300, on);
                            l.comando("RECTANG · ¿Primer punto?", "»");
                        }),
                        new Paso("2. Tóquelo, o toque el botón 0,0, o dígale a Alex «cero cero»", (l, on) -> {
                            l.origen(90, 300, on);
                            l.dedo(90, 340);
                            l.boton("0,0", 20, 40, on);
                        }),
                        new Paso("3. La figura queda amarrada al origen", (l, on) -> {
                            l.rect(90, 140, 300, 300, on ? Lienzo.VERDE : Lienzo.BLANCO);
                            l.origen(90, 300, true);
                        })),
                new Video("Línea con largo<ángulo",
                        new Paso("1. Escriba el largo, el signo < y el ángulo. Ej.: 200<45", (l, on) -> {
                            l.comando("LINE · ¿Siguiente punto? (largo<ángulo)", "» 200<45" + (on ? "|" : ""));
                            l.tecla("<", 150, 360, on);
                        }),
                        new Paso("2. 0° es hacia la derecha y 90° hacia arriba, como en AutoCAD", (l, on) -> {
                            l.flecha(180, 260, 300, 260, "0°", on);
                            l.flecha(180, 260, 180, 130, "90°", !on);
                            l.linea(180, 260, 265, 175, Lienzo.NARANJA, 4);
                            l.texto("45°", 230, 245, Lienzo.NARANJA, 16);
                        })),
                new Video("Los íconos de ChpWork",
                        new Paso("1. En el celular cada trabajo tiene su ícono con su nombre", (l, on) -> {
                            String[] n = {"Work", "Profile", "Sheet", "Alucobond", "Wood", "Cabinet", "House", "Roof", "Pipe", "Assembly", "Cut"};
                            for (int i = 0; i < n.length; i++) l.icono(n[i], 30 + (i % 4) * 80, 50 + (i / 4) * 95, false);
                        }),
                        new Paso("2. House abre directo la casa; Cut, las listas de corte; Pipe, la tubería", (l, on) -> {
                            String[] n = {"Work", "Profile", "Sheet", "Alucobond", "Wood", "Cabinet", "House", "Roof", "Pipe", "Assembly", "Cut"};
                            for (int i = 0; i < n.length; i++) l.icono(n[i], 30 + (i % 4) * 80, 50 + (i / 4) * 95, on && (i == 6 || i == 10 || i == 8));
                        }),
                        new Paso("3. Work abre ChpWork completo, con su ☰ como siempre", (l, on) -> {
                            String[] n = {"Work", "Profile", "Sheet", "Alucobond", "Wood", "Cabinet", "House", "Roof", "Pipe", "Assembly", "Cut"};
                            for (int i = 0; i < n.length; i++) l.icono(n[i], 30 + (i % 4) * 80, 50 + (i / 4) * 95, on && i == 0);
                        })),
                // ---------------- v9.0 · tanda 2 ----------------
                new Video("Cotas ▾ como en AutoCAD",
                        new Paso("1. Abajo toque «Cotas ▾» y escoja la que necesita (Lineal, Ángulo, Radio…)", (l, on) -> {
                            l.boton("Cotas ▾", 135, 330, on);
                            l.texto("↔ Lineal   ⤢ Alineada   ∠ Ángulo", 180, 200, Lienzo.SUAVE, 14);
                            l.texto("◔ Radio   ⌀ Diámetro   ⌖ Coordenada", 180, 230, Lienzo.SUAVE, 14);
                        }),
                        new Paso("2. Toque el primer punto y el segundo (el cuadrito verde los agarra)", (l, on) -> {
                            l.rect(80, 160, 280, 280, Lienzo.BLANCO);
                            l.marcaEnd(80, 280); l.marcaEnd(280, 280);
                            l.numero("1", 80, 280, !on); l.numero("2", 280, 280, on);
                            l.dedo(on ? 290 : 90, 300);
                        }),
                        new Paso("3. Sale solo el número. Esa cota queda amarrada a los dos puntos", (l, on) -> {
                            l.rect(80, 160, 280, 280, Lienzo.BLANCO);
                            l.texto("200", 180, 305, on ? Lienzo.NARANJA : Lienzo.SUAVE, 18);
                        })),
                new Video("Cota de ángulo y girar la línea",
                        new Paso("1. Cotas ▾ → Ángulo. Toque la primera línea y la segunda", (l, on) -> {
                            l.linea(80, 300, 300, 300, on ? Lienzo.NARANJA : Lienzo.BLANCO, 3);
                            l.linea(80, 300, 230, 150, on ? Lienzo.BLANCO : Lienzo.NARANJA, 3);
                            l.texto("45°", 150, 280, Lienzo.SUAVE, 16);
                        }),
                        new Paso("2. Toque el 45°, escriba 60 y ENTER", (l, on) -> {
                            l.linea(80, 300, 300, 300, Lienzo.BLANCO, 3);
                            l.linea(80, 300, 230, 150, Lienzo.BLANCO, 3);
                            if (on) l.anillo(150, 276, 22, Lienzo.NARANJA);
                            l.comando("Ángulo · escriba el nuevo y ENTER", "» 60" + (on ? "|" : ""));
                        }),
                        new Paso("3. Toque la línea que gira (1 o 2). La otra se queda quieta", (l, on) -> {
                            l.linea(80, 300, 300, 300, Lienzo.BLANCO, 3);
                            l.linea(80, 300, on ? 186 : 230, on ? 116 : 150, on ? Lienzo.VERDE : Lienzo.BLANCO, 3);
                            l.numero("2", on ? 186 : 230, on ? 116 : 150, true);
                            l.texto("60°", 150, 280, Lienzo.SUAVE, 16);
                        })),
                new Video("Amarrado 🔒: se mueve con la cota",
                        new Paso("1. Cuando usted cambia la cota al borde, la figura queda amarrada 🔒", (l, on) -> {
                            l.rect(60, 120, 300, 320, Lienzo.BLANCO);
                            l.anillo(200, 220, 22, Lienzo.BLANCO);
                            l.punteada(60, 220, 200, 220);
                            l.texto("🔒140", 130, 210, on ? Lienzo.NARANJA : Lienzo.BLANCO, 16);
                        }),
                        new Paso("2. MOVE no la mueve: le avisa que está amarrada", (l, on) -> {
                            l.rect(60, 120, 300, 320, Lienzo.BLANCO);
                            l.anillo(200, 220, 22, on ? Lienzo.NARANJA : Lienzo.BLANCO);
                            l.texto("🔒 Está amarrado", 180, 360, Lienzo.NARANJA, 16);
                        }),
                        new Paso("3. Para moverla: toque la cota 🔒 y escriba la medida nueva", (l, on) -> {
                            l.rect(60, 120, 300, 320, Lienzo.BLANCO);
                            l.anillo(on ? 160 : 200, 220, 22, on ? Lienzo.VERDE : Lienzo.BLANCO);
                            l.texto(on ? "🔒100" : "🔒140", 120, 210, Lienzo.BLANCO, 16);
                            l.dedo(130, 230);
                        })),
                new Video("El doctor: ¿dónde está abierto?",
                        new Paso("1. Si FINALIZAR no deja, el doctor muestra las puntas sueltas en rojo", (l, on) -> {
                            l.linea(80, 300, 280, 300, Lienzo.BLANCO, 3);
                            l.linea(280, 300, 280, 140, Lienzo.BLANCO, 3);
                            l.linea(280, 140, 90, 140, Lienzo.BLANCO, 3);
                            l.linea(80, 150, 80, 300, Lienzo.BLANCO, 3);
                            if (on) { l.anillo(90, 140, 12, Lienzo.ROJO); l.anillo(80, 150, 12, Lienzo.ROJO); }
                        }),
                        new Paso("2. «Arreglar lo pequeño» cierra el hueco solo", (l, on) -> {
                            l.rect(80, 140, 280, 300, on ? Lienzo.VERDE : Lienzo.BLANCO);
                            l.boton("Arreglar lo pequeño", 75, 345, on);
                        })),
                new Video("UNION y SUBTRACT",
                        new Paso("1. Modificar ▾ → UNION. Toque adentro de cada figura", (l, on) -> {
                            l.rect(60, 180, 200, 300, Lienzo.BLANCO);
                            l.rect(160, 130, 300, 250, Lienzo.BLANCO);
                            l.dedo(on ? 250 : 100, on ? 170 : 260);
                        }),
                        new Paso("2. Quedan unidas en una sola figura (sin la raya del medio)", (l, on) -> {
                            int c = on ? Lienzo.VERDE : Lienzo.BLANCO;
                            l.linea(60, 180, 160, 180, c, 3); l.linea(160, 180, 160, 130, c, 3); l.linea(160, 130, 300, 130, c, 3);
                            l.linea(300, 130, 300, 250, c, 3); l.linea(300, 250, 200, 250, c, 3); l.linea(200, 250, 200, 300, c, 3);
                            l.linea(200, 300, 60, 300, c, 3); l.linea(60, 300, 60, 180, c, 3);
                        }),
                        new Paso("3. SUBTRACT: la primera se queda y la segunda se le quita", (l, on) -> {
                            int c = on ? Lienzo.VERDE : Lienzo.BLANCO;
                            l.linea(60, 180, 160, 180, c, 3); l.linea(160, 180, 160, 250, c, 3); l.linea(160, 250, 200, 250, c, 3);
                            l.linea(200, 250, 200, 300, c, 3); l.linea(200, 300, 60, 300, c, 3); l.linea(60, 300, 60, 180, c, 3);
                            if (!on) l.rect(160, 130, 300, 250, Lienzo.SUAVE);
                        })),
                new Video("UCS: el 0,0 donde usted quiera",
                        new Paso("1. Ayudas ▾ → UCS… → Poner el 0,0 en un punto", (l, on) -> {
                            l.boton("UCS…", 150, 330, on);
                            l.rect(120, 150, 300, 270, Lienzo.BLANCO);
                            l.origen(60, 300, false);
                        }),
                        new Paso("2. Toque la esquina: ahí queda el 0,0 y el dibujo se corre", (l, on) -> {
                            l.rect(120, 150, 300, 270, Lienzo.BLANCO);
                            l.origen(120, 270, on);
                            l.dedo(130, 290);
                        })),
                new Video("COPY y MIRROR",
                        new Paso("1. COPY: toque la figura, el punto base y el destino (puede repetir)", (l, on) -> {
                            l.anillo(110, 220, 40, Lienzo.BLANCO);
                            if (on) l.anillo(250, 220, 40, Lienzo.VERDE);
                            l.flecha(110, 220, 250, 220, "", on);
                        }),
                        new Paso("2. MIRROR: toque la figura y dos puntos de la línea de espejo", (l, on) -> {
                            l.linea(70, 300, 150, 160, Lienzo.BLANCO, 3);
                            l.punteada(180, 120, 180, 320);
                            if (on) l.linea(290, 300, 210, 160, Lienzo.VERDE, 3);
                        })),
                // ---------------- v9.1 · tanda 3 ----------------
                new Video("No se acota dos veces (como Inventor)",
                        new Paso("1. El número de la línea YA es su cota (las líneas de cota no se ven)", (l, on) -> {
                            l.linea(60, 300, 300, 160, Lienzo.BLANCO, 3);
                            l.texto("278", 170, 215, on ? Lienzo.NARANJA : Lienzo.SUAVE, 18);
                        }),
                        new Paso("2. Si pide otra cota de lo mismo, la app no la deja: la amarra 🔒", (l, on) -> {
                            l.linea(60, 300, 300, 160, Lienzo.BLANCO, 3);
                            l.texto("🔒278", 170, 215, Lienzo.BLANCO, 18);
                            l.texto("Ya está acotada", 180, 360, on ? Lienzo.NARANJA : Lienzo.SUAVE, 16);
                        })),
                new Video("ARRAY: repetir huecos",
                        new Paso("1. Modificar ▾ → ARRAY y toque el círculo", (l, on) -> {
                            l.rect(40, 140, 320, 300, Lienzo.BLANCO);
                            l.anillo(80, 260, 14, on ? Lienzo.NARANJA : Lienzo.BLANCO);
                            l.dedo(90, 280);
                        }),
                        new Paso("2. Rectangular: columnas 4 a 70 mm, filas 2 a 80 mm", (l, on) -> {
                            l.rect(40, 140, 320, 300, Lienzo.BLANCO);
                            for (int f = 0; f < 2; f++) for (int c = 0; c < 4; c++)
                                l.anillo(80 + c * 70, 260 - f * 80, 14, (f == 0 && c == 0) || !on ? Lienzo.BLANCO : Lienzo.VERDE);
                        }),
                        new Paso("3. Circular: toque el centro, cuántos (6) y 360°", (l, on) -> {
                            l.anillo(180, 220, 90, Lienzo.BLANCO);
                            for (int i = 0; i < 6; i++) {
                                double a = Math.toRadians(90 + 60 * i);
                                l.anillo(180 + (float) (60 * Math.cos(a)), 220 - (float) (60 * Math.sin(a)), 10, i == 0 || !on ? Lienzo.BLANCO : Lienzo.VERDE);
                            }
                        })),
                new Video("El plano para imprimir (PDF)",
                        new Paso("1. En la pieza 3D toque 📄 PLANO", (l, on) -> {
                            l.boton("📄 PLANO", 130, 330, on);
                        }),
                        new Paso("2. Sale la hoja carta: arriba, frente y lado, todo en negro con sus cotas", (l, on) -> {
                            l.rect(60, 40, 300, 360, Lienzo.BLANCO);
                            l.rect(90, 80, 200, 150, on ? Lienzo.VERDE : Lienzo.BLANCO);
                            l.rect(90, 200, 200, 230, Lienzo.BLANCO);
                            l.rect(230, 200, 280, 230, Lienzo.BLANCO);
                            l.rect(60, 320, 300, 360, Lienzo.SUAVE);
                        }),
                        new Paso("3. Toque la hoja para acercar. 💾 GUARDAR PDF lo deja en Descargas/MiBarra/ChpWork/Planos", (l, on) -> {
                            l.boton("💾 GUARDAR PDF", 100, 330, on);
                        })),
                // ---------------- v9.2 ----------------
                new Video("FILLET: redondear una esquina",
                        new Paso("1. Modificar ▾ → FILLET, escriba el radio (ej. 30) y ENTER", (l, on) -> {
                            l.linea(60, 320, 60, 120, Lienzo.BLANCO, 3);
                            l.linea(60, 120, 300, 120, Lienzo.BLANCO, 3);
                            l.comando("FILLET · ¿Radio?", "» 30" + (on ? "|" : ""));
                        }),
                        new Paso("2. Toque las dos líneas de la esquina", (l, on) -> {
                            l.linea(60, 320, 60, 120, on ? Lienzo.NARANJA : Lienzo.BLANCO, 3);
                            l.linea(60, 120, 300, 120, on ? Lienzo.BLANCO : Lienzo.NARANJA, 3);
                            l.dedo(on ? 70 : 200, on ? 250 : 130);
                        }),
                        new Paso("3. Queda la esquina redonda. Toque R30 para cambiar el radio cuando quiera", (l, on) -> {
                            l.linea(60, 320, 60, 180, Lienzo.VERDE, 3);
                            l.linea(120, 120, 300, 120, Lienzo.VERDE, 3);
                            for (int i = 0; i < 9; i++) {
                                double a1 = Math.toRadians(90 + i * 10), a2 = Math.toRadians(100 + i * 10);
                                l.linea(120 + (float) (60 * Math.cos(a1)), 180 - (float) (60 * Math.sin(a1)), 120 + (float) (60 * Math.cos(a2)), 180 - (float) (60 * Math.sin(a2)), Lienzo.VERDE, 3);
                            }
                            l.texto("R30", 110, 165, on ? Lienzo.NARANJA : Lienzo.SUAVE, 16);
                        })),
                new Video("Perforar de lado (el canto)",
                        new Paso("1. En la pieza 3D toque el canto (la cara del lado)", (l, on) -> {
                            l.rect(60, 180, 300, 260, Lienzo.BLANCO);
                            l.rect(60, 260, 300, 290, on ? Lienzo.NARANJA : Lienzo.BLANCO);
                            l.dedo(180, 300);
                        }),
                        new Paso("2. «Boceto en este lado»: dibuje el círculo y amárrelo a los bordes", (l, on) -> {
                            l.rect(40, 160, 320, 240, Lienzo.BLANCO);
                            l.anillo(180, 200, 14, on ? Lienzo.NARANJA : Lienzo.BLANCO);
                        }),
                        new Paso("3. FINALIZAR: profundidad o PASANTE (atraviesa hasta el otro borde)", (l, on) -> {
                            l.boton("PASANTE", 130, 330, on);
                        })),
                new Video("Montaje: armar piezas",
                        new Paso("1. ☰ → Montaje nuevo. ➕ PIEZA trae una pieza guardada", (l, on) -> {
                            l.boton("➕ PIEZA", 40, 340, on);
                            l.rect(60, 220, 180, 260, Lienzo.BLANCO);
                        }),
                        new Paso("2. Traiga otra, tóquela y ✥ MOVER → «Encima de otra»", (l, on) -> {
                            l.rect(60, 220, 180, 260, Lienzo.BLANCO);
                            l.rect(on ? 90 : 220, on ? 170 : 220, on ? 150 : 280, on ? 220 : 260, on ? Lienzo.VERDE : Lienzo.NARANJA);
                        }),
                        new Paso("3. 📋 LISTA: cuántas piezas y cuánto pesa todo. 💾 GUARDAR", (l, on) -> {
                            l.texto("2 × Platina · 0.850 kg", 180, 200, on ? Lienzo.VERDE : Lienzo.BLANCO, 15);
                            l.texto("Total: 1.700 kg", 180, 230, Lienzo.BLANCO, 15);
                        })),
                new Video("Plano: correr una cota",
                        new Paso("1. En el plano, ponga el dedo sobre el número de la cota y arrástrelo", (l, on) -> {
                            l.rect(60, 120, 300, 260, Lienzo.BLANCO);
                            l.texto("200", 180, on ? 300 : 285, Lienzo.NARANJA, 16);
                            l.dedo(190, on ? 315 : 300);
                        }),
                        new Paso("2. ↺ ORDENAR (o «Alex, organiza las cotas») las deja como al principio", (l, on) -> {
                            l.boton("↺ ORDENAR", 120, 330, on);
                        })),
                // ---------------- v9.3 ----------------
                new Video("House: ladrillos de los muros",
                        new Paso("1. Abra House (la casa) y toque 🧱 Materiales", (l, on) -> {
                            l.rect(60, 100, 300, 280, Lienzo.BLANCO);
                            l.linea(180, 100, 180, 280, Lienzo.BLANCO, 3);
                            l.boton("🧱 Materiales", 100, 330, on);
                        }),
                        new Paso("2. Escoja el ladrillo (farol, tolete, bloque) o escriba ancho × alto × largo", (l, on) -> {
                            l.rect(100, 160, 260, 220, on ? Lienzo.NARANJA : Lienzo.BLANCO);
                            l.texto("12 × 20 × 30 cm", 180, 250, Lienzo.BLANCO, 16);
                        }),
                        new Paso("3. Le da cuántos ladrillos, bultos de cemento y arena, ya descontando puertas y ventanas", (l, on) -> {
                            l.texto("🧱 1.540 ladrillos", 180, 170, on ? Lienzo.VERDE : Lienzo.BLANCO, 16);
                            l.texto("🪣 21 bultos de cemento", 180, 205, Lienzo.BLANCO, 16);
                            l.texto("⛰ 2.9 m³ de arena", 180, 240, Lienzo.BLANCO, 16);
                        }),
                        new Paso("4. 🖨 PDF carta para imprimir, o 📋 Copiar para mandarlo por WhatsApp", (l, on) -> {
                            l.boton("🖨 PDF", 60, 330, on);
                            l.boton("📋 Copiar", 200, 330, !on);
                        })),
                // ---------------- v9.4 ----------------
                new Video("Elevación o perforación",
                        new Paso("1. Toque la cara de la pieza. Lo que dibuje queda adentro de la cara y amarrado 🔒", (l, on) -> {
                            l.rect(60, 120, 300, 300, Lienzo.BLANCO);
                            l.anillo(on ? 120 : 330, 180, 20, on ? Lienzo.VERDE : Lienzo.ROJO);
                            if (on) l.texto("🔒60", 90, 175, Lienzo.BLANCO, 13);
                        }),
                        new Paso("2. FINALIZAR pregunta: ⬇ PERFORACIÓN o ⬆ ELEVACIÓN", (l, on) -> {
                            l.boton("⬇ PERFORACIÓN", 40, 200, !on);
                            l.boton("⬆ ELEVACIÓN", 200, 200, on);
                        }),
                        new Paso("3. Elevación: escriba cuánto sube y queda el taco encima de la lámina", (l, on) -> {
                            l.rect(60, 260, 300, 300, Lienzo.BLANCO);
                            l.rect(150, on ? 190 : 240, 210, 260, on ? Lienzo.VERDE : Lienzo.BLANCO);
                        })),
                // ---------------- v9.5 ----------------
                new Video("Roof: tejas y canal",
                        new Paso("1. Abra Roof, escriba las medidas de la casa y escoja las tejas y la canal", (l, on) -> {
                            l.linea(60, 260, 180, 160, Lienzo.BLANCO, 3);
                            l.linea(180, 160, 300, 260, Lienzo.BLANCO, 3);
                            l.texto("Zinc · Eternit · PVC", 180, 300, on ? Lienzo.NARANJA : Lienzo.SUAVE, 15);
                        }),
                        new Paso("2. «Armar el techo» hace la estructura y de una le da la lista de tejas y canal", (l, on) -> {
                            for (int i = 0; i < 6; i++) l.linea(80 + i * 40, 250 - (i < 3 ? i : 5 - i) * 30, 100 + i * 40, 250 - (i < 3 ? i : 5 - i) * 30, Lienzo.SUAVE, 2);
                            l.linea(60, 270, 300, 270, on ? Lienzo.AZUL : Lienzo.BLANCO, 4);
                            l.texto("🟫 48 tejas · ⛰ 13 caballetes", 180, 320, on ? Lienzo.VERDE : Lienzo.BLANCO, 14);
                        }),
                        new Paso("3. «🧾 Tejas y canal» saca solo la lista, sin armar nada", (l, on) -> {
                            l.boton("🧾 Tejas y canal", 95, 330, on);
                        })),
                new Video("Pipe: tuberías y energía",
                        new Paso("1. Abra Pipe y escoja el sistema: agua fría, caliente, desagüe, eléctrica, gas, galvanizado…", (l, on) -> {
                            l.boton("Agua fría", 30, 160, on);
                            l.boton("Eléctrica", 190, 160, !on);
                        }),
                        new Paso("2. ➕ Tramo (diámetro y largo), ➕ Accesorio y ➕ Punto (lavamanos, toma…)", (l, on) -> {
                            l.linea(60, 220, 300, 220, on ? Lienzo.AZUL : Lienzo.BLANCO, 5);
                            l.anillo(300, 220, 10, Lienzo.NARANJA);
                        }),
                        new Paso("3. 🧾 Materiales: tubos, accesorios de cada punto y, en la eléctrica, los breakers sugeridos", (l, on) -> {
                            l.texto("• 3 tubos Ø1/2\" de 6 m", 180, 180, Lienzo.BLANCO, 14);
                            l.texto("• Tomas: 2 × breaker 1×20 A", 180, 215, on ? Lienzo.VERDE : Lienzo.BLANCO, 14);
                        })),
                // ---------------- v9.6 ----------------
                new Video("Restricciones (como Inventor)",
                        new Paso("1. Cotas ▾ → ⊥ Restricciones y escoja: horizontal, vertical, paralela…", (l, on) -> {
                            l.linea(60, 260, 300, on ? 230 : 200, Lienzo.BLANCO, 3);
                            l.texto("═ Horizontal", 180, 320, on ? Lienzo.NARANJA : Lienzo.SUAVE, 16);
                        }),
                        new Paso("2. Toque la línea: queda derecha y marcada con ═ (o ‖ si es vertical)", (l, on) -> {
                            l.linea(60, 260, 300, 260, on ? Lienzo.VERDE : Lienzo.BLANCO, 3);
                            l.texto("═ 240", 180, 245, Lienzo.BLANCO, 15);
                        }),
                        new Paso("3. Paralela o perpendicular: primero la que manda y después la que se acomoda", (l, on) -> {
                            l.linea(60, 300, 300, 300, Lienzo.BLANCO, 3);
                            l.linea(120, 290, on ? 120 : 200, on ? 150 : 170, on ? Lienzo.VERDE : Lienzo.NARANJA, 3);
                            l.texto("⊥", 135, 280, Lienzo.BLANCO, 16);
                        })),
                new Video("Hablarle a Alex",
                        new Paso("1. Toque ALEX (se pone verde) y hable: «línea», «círculo», «redondear», «plano»", (l, on) -> {
                            l.tecla("ALEX", 120, 250, on);
                        }),
                        new Paso("2. También abre secciones: «abre la casa», «techo», «tubería», «cortes», «aprender»", (l, on) -> {
                            l.texto("«abre la casa»", 180, 200, on ? Lienzo.VERDE : Lienzo.BLANCO, 18);
                        }))
        };
    }

    // ------------------------------------------------------------------
    //  la lista y el reproductor
    // ------------------------------------------------------------------

    static void lista(Activity a) {
        final Video[] vs = videos();
        String[] t = new String[vs.length];
        for (int i = 0; i < vs.length; i++) t[i] = "▶  " + vs[i].titulo + "  (" + vs[i].pasos.length + " pasos)";
        new AlertDialog.Builder(a).setTitle("▶ Aprender · ¿qué video necesita?")
                .setItems(t, (d, w) -> ver(a, vs[w])).setNegativeButton("Cerrar", null).show();
    }

    static void ver(Activity a, Video v) {
        final float dp = a.getResources().getDisplayMetrics().density;
        final Dialog d = new Dialog(a, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout raiz = new LinearLayout(a);
        raiz.setOrientation(LinearLayout.VERTICAL);
        raiz.setBackgroundColor(0xFF0E121A);

        TextView tit = new TextView(a);
        tit.setText("▶ " + v.titulo);
        tit.setTextColor(0xFFFFFFFF);
        tit.setTextSize(17);
        tit.setTypeface(Typeface.DEFAULT_BOLD);
        tit.setPadding((int) (14 * dp), (int) (12 * dp), (int) (14 * dp), (int) (6 * dp));
        raiz.addView(tit);

        final Lienzo lz = new Lienzo(a);
        raiz.addView(lz, new LinearLayout.LayoutParams(-1, 0, 1));

        final TextView cap = new TextView(a);
        cap.setTextColor(0xFFFFFFFF);
        cap.setTextSize(19);
        cap.setGravity(Gravity.CENTER);
        cap.setPadding((int) (14 * dp), (int) (10 * dp), (int) (14 * dp), (int) (10 * dp));
        cap.setMinLines(3);
        raiz.addView(cap);

        LinearLayout barra = new LinearLayout(a);
        barra.setPadding((int) (8 * dp), (int) (4 * dp), (int) (8 * dp), (int) (10 * dp));
        final TextView prev = boton(a, "◀", 0xFF37474F, dp), cuenta = boton(a, "", 0xFF1F2630, dp),
                sig = boton(a, "▶", 0xFF1565C0, dp), cerrar = boton(a, "✕ Cerrar", 0xFF7A503C, dp);
        View[] bs = {prev, cuenta, sig, cerrar};
        float[] pesos = {1, 1.4f, 1, 1.4f};
        for (int i = 0; i < bs.length; i++) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, (int) (50 * dp), pesos[i]);
            lp.setMargins((int) (4 * dp), 0, (int) (4 * dp), 0);
            barra.addView(bs[i], lp);
        }
        raiz.addView(barra);
        d.setContentView(raiz);

        final Handler h = new Handler(Looper.getMainLooper());
        final int[] k = {0};
        final Runnable[] mostrar = new Runnable[1];
        final Runnable avanzar = () -> { if (k[0] < v.pasos.length - 1) { k[0]++; mostrar[0].run(); } };
        mostrar[0] = () -> {
            h.removeCallbacksAndMessages(null);
            lz.paso = v.pasos[k[0]];
            cap.setText(v.pasos[k[0]].texto);
            cuenta.setText("Paso " + (k[0] + 1) + " de " + v.pasos.length);
            lz.invalidate();
            h.postDelayed(avanzar, PASO_MS);
        };
        prev.setOnClickListener(x -> { if (k[0] > 0) { k[0]--; mostrar[0].run(); } });
        sig.setOnClickListener(x -> { if (k[0] < v.pasos.length - 1) { k[0]++; mostrar[0].run(); } else d.dismiss(); });
        cerrar.setOnClickListener(x -> d.dismiss());
        d.setOnDismissListener(x -> { h.removeCallbacksAndMessages(null); lz.paso = null; });
        mostrar[0].run();
        d.show();
    }

    private static TextView boton(Context c, String t, int col, float dp) {
        TextView b = new TextView(c);
        b.setText(t);
        b.setTextColor(0xFFFFFFFF);
        b.setTextSize(15);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setGravity(Gravity.CENTER);
        GradientDrawable g = new GradientDrawable();
        g.setColor(col);
        g.setCornerRadius(9 * dp);
        b.setBackground(g);
        return b;
    }

    // ------------------------------------------------------------------
    //  el lienzo: dibuja en una hoja de 360 × 420 que se ajusta a la pantalla
    // ------------------------------------------------------------------

    static final class Lienzo extends View {
        static final int BLANCO = 0xFFE6ECF5, SUAVE = 0xFF8C9BB4, NARANJA = 0xFFFF9800, VERDE = 0xFF3CFF78, AZUL = 0xFF78C8FF, ROJO = 0xFFFF3B3B;
        Paso paso;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float k, ox, oy;
        private final float dp;
        private Canvas c;

        Lienzo(Context ctx) {
            super(ctx);
            dp = ctx.getResources().getDisplayMetrics().density;
            p.setStrokeCap(Paint.Cap.ROUND);
        }

        @Override
        protected void onDraw(Canvas cv) {
            cv.drawColor(0xFF0E121A);
            if (paso == null) return;
            k = Math.min(getWidth() / 360f, getHeight() / 420f);
            ox = (getWidth() - 360 * k) / 2;
            oy = (getHeight() - 420 * k) / 2;
            c = cv;
            boolean on = (System.currentTimeMillis() / 600) % 2 == 0;   // titila
            paso.e.dibujar(this, on);
            postInvalidateDelayed(300);
        }

        private float X(float x) { return ox + x * k; }
        private float Y(float y) { return oy + y * k; }

        private void trazo(int col, float w) {
            p.setStyle(Paint.Style.STROKE);
            p.setPathEffect(null);
            p.setColor(col);
            p.setStrokeWidth(w * k);
        }

        void linea(float x1, float y1, float x2, float y2, int col, float w) {
            trazo(col, w);
            c.drawLine(X(x1), Y(y1), X(x2), Y(y2), p);
        }

        void punteada(float x1, float y1, float x2, float y2) {
            trazo(AZUL, 3);
            p.setPathEffect(new DashPathEffect(new float[]{10 * k, 8 * k}, 0));
            c.drawLine(X(x1), Y(y1), X(x2), Y(y2), p);
            p.setPathEffect(null);
        }

        void rect(float x1, float y1, float x2, float y2, int col) {
            trazo(col, 3);
            c.drawRect(X(x1), Y(y1), X(x2), Y(y2), p);
        }

        void anillo(float x, float y, float r, int col) {
            trazo(col, 3);
            c.drawCircle(X(x), Y(y), r * k, p);
        }

        void texto(String t, float x, float y, int col, float sp) {
            p.setStyle(Paint.Style.FILL);
            p.setColor(col);
            p.setTextSize(sp * k);
            p.setFakeBoldText(true);
            p.setTextAlign(Paint.Align.CENTER);
            c.drawText(t, X(x), Y(y), p);
        }

        /** El dedo que toca (círculo claro). */
        void dedo(float x, float y) {
            p.setStyle(Paint.Style.FILL);
            p.setColor(0x55FFFFFF);
            c.drawCircle(X(x), Y(y), 22 * k, p);
            trazo(0xAAFFFFFF, 2);
            c.drawCircle(X(x), Y(y), 22 * k, p);
        }

        void mira(float x, float y) {
            trazo(BLANCO, 1.5f);
            c.drawLine(X(x - 22), Y(y), X(x + 22), Y(y), p);
            c.drawLine(X(x), Y(y - 22), X(x), Y(y + 22), p);
        }

        void marcaEnd(float x, float y) {
            trazo(VERDE, 3);
            c.drawRect(X(x - 9), Y(y - 9), X(x + 9), Y(y + 9), p);
            texto("Endpoint", x + 50, y + 28, VERDE, 13);
        }

        void numero(String n, float x, float y, boolean on) {
            p.setStyle(Paint.Style.FILL);
            p.setColor(on ? 0xFFFFDC00 : 0xFFB8A000);
            c.drawCircle(X(x + 18), Y(y - 18), (on ? 17 : 14) * k, p);
            texto(n, x + 18, y - 12, 0xFF141414, 17);
        }

        void origen(float x, float y, boolean on) {
            int col = on ? NARANJA : 0x88FF9800;
            trazo(col, on ? 4 : 2.5f);
            c.drawCircle(X(x), Y(y), (on ? 13 : 9) * k, p);
            c.drawLine(X(x - 18), Y(y), X(x + 18), Y(y), p);
            c.drawLine(X(x), Y(y - 18), X(x), Y(y + 18), p);
            texto("0,0", x + 28, y + 26, col, 15);
        }

        void flecha(float x1, float y1, float x2, float y2, String t, boolean on) {
            linea(x1, y1, x2, y2, on ? VERDE : SUAVE, 2.5f);
            texto(t, x2 + (x2 > x1 ? 22 : 0), y2 + (y2 < y1 ? -10 : 5), on ? VERDE : SUAVE, 15);
        }

        void comando(String aviso, String linea) {
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFF080C12);
            c.drawRoundRect(new RectF(X(10), Y(20), X(350), Y(78)), 8 * k, 8 * k, p);
            p.setTextAlign(Paint.Align.LEFT);
            p.setFakeBoldText(false);
            p.setColor(0xFFC8D2E1);
            p.setTextSize(12 * k);
            c.drawText(aviso, X(20), Y(42), p);
            p.setColor(0xFFFFC83C);
            p.setTextSize(18 * k);
            p.setFakeBoldText(true);
            c.drawText(linea, X(20), Y(68), p);
        }

        void boton(String t, float x, float y, boolean on) {
            float w = Math.max(60, t.length() * 10 + 20);
            p.setStyle(Paint.Style.FILL);
            p.setColor(on ? 0xFF1565C0 : 0xFF223047);
            c.drawRoundRect(new RectF(X(x), Y(y), X(x + w), Y(y + 40)), 8 * k, 8 * k, p);
            if (on) { trazo(0xFFFFDC00, 3); c.drawRoundRect(new RectF(X(x), Y(y), X(x + w), Y(y + 40)), 8 * k, 8 * k, p); }
            texto(t, x + w / 2, y + 26, 0xFFFFFFFF, 14);
        }

        void tecla(String t, float x, float y, boolean on) {
            p.setStyle(Paint.Style.FILL);
            p.setColor(on ? 0xFF2E9E43 : 0xFF3A4556);
            c.drawRoundRect(new RectF(X(x), Y(y), X(x + 90), Y(y + 46)), 9 * k, 9 * k, p);
            if (on) { trazo(0xFFFFDC00, 3); c.drawRoundRect(new RectF(X(x), Y(y), X(x + 90), Y(y + 46)), 9 * k, 9 * k, p); }
            texto(t, x + 45, y + 30, 0xFFFFFFFF, 17);
        }

        void casilla(String t, float x, float y, boolean marcada, boolean on) {
            trazo(on ? 0xFFFFDC00 : BLANCO, 2.5f);
            c.drawRect(X(x), Y(y), X(x + 24), Y(y + 24), p);
            if (marcada) {
                trazo(VERDE, 3.5f);
                c.drawLine(X(x + 5), Y(y + 12), X(x + 10), Y(y + 19), p);
                c.drawLine(X(x + 10), Y(y + 19), X(x + 20), Y(y + 5), p);
            }
            p.setStyle(Paint.Style.FILL);
            p.setTextAlign(Paint.Align.LEFT);
            p.setColor(on ? 0xFFFFDC00 : BLANCO);
            p.setTextSize(16 * k);
            p.setFakeBoldText(false);
            c.drawText(t, X(x + 36), Y(y + 18), p);
        }

        void icono(String n, float x, float y, boolean on) {
            int col;
            switch (n) {
                case "Work": col = 0xFF185FA5; break;
                case "Profile": col = 0xFF0F6E56; break;
                case "Sheet": col = 0xFF854F0B; break;
                case "Alucobond": col = 0xFF534AB7; break;
                case "Wood": col = 0xFF633806; break;
                case "Cabinet": col = 0xFF993C1D; break;
                case "House": col = 0xFFD85A30; break;
                case "Roof": col = 0xFF3B6D11; break;
                case "Pipe": col = 0xFF0C447C; break;
                case "Assembly": col = 0xFFA32D2D; break;
                default: col = 0xFF5E5E5E;
            }
            p.setStyle(Paint.Style.FILL);
            p.setColor(col);
            float s = on ? 60 : 54, d = (60 - s) / 2;
            c.drawRoundRect(new RectF(X(x + d), Y(y + d), X(x + d + s), Y(y + d + s)), 14 * k, 14 * k, p);
            if (on) { trazo(0xFFFFDC00, 3); c.drawRoundRect(new RectF(X(x - 3), Y(y - 3), X(x + 63), Y(y + 63)), 15 * k, 15 * k, p); }
            texto(n.substring(0, 1), x + 30, y + 40, 0xFFFFFFFF, 24);
            texto(n, x + 30, y + 80, on ? 0xFFFFDC00 : BLANCO, 12);
        }
    }
}
