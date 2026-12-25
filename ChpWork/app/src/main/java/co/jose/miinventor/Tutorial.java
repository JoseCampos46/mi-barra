package co.jose.miinventor;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * v6.9 · El manual de cada sección: imagen arriba y la explicación debajo.
 * Las imágenes salen de assets/tutorial/<seccion>_<n>.png (pantallazos reales); si falta una, sale un cuadro con su ícono.
 * Se va acomodando con cada versión.
 */
final class Tutorial {
    private Tutorial() { }

    static final int GENERAL = 0, PIEZA = 1, LAMINA = 2, ALUCOBOND = 3, CASA = 4, MONTAJE = 5, GABINETES = 6, CORTE = 7, CLOSETS = 8, INSTALACIONES = 9, COTIZAR = 10;
    static final String[] CLAVES = {"general", "pieza", "lamina", "alucobond", "casa", "montaje", "gabinetes", "corte", "closets", "instalaciones", "cotizar"};
    static final String[] TITULOS = {"📖 Tutorial general", "🟩 Perfil", "📐 Lámina", "▦ Alucobond", "🏠 Casa", "🧩 Montaje", "🗄 Gabinetes", "✂ Cortes", "🚪 Clósets", "🚰 Instalaciones y PVC", "💰 Cotizar"};

    /** Cada paso: {ícono, explicación}. */
    static final String[][][] PASOS = {
            {   // general
                    {"☰", "El menú de las tres rayitas (izquierda): escoja en qué va a trabajar. Siempre arranca en una pantalla nueva y limpia."},
                    {"📁", "Arriba en ☰ está el Proyecto (ej. Casa José). Cada proyecto tiene sus carpetas: Hierro, Aluminio, Madera, Lámina, Alucobond, Vidrio, Casa y Montaje. Lo de antes queda en «Lo de antes (MiInventor)»."},
                    {"⋮", "El menú de la derecha: guardar, librería, PDF, DXF, WhatsApp, tutorial de la sección y cerrar."},
                    {"⬛⬜", "En ☰ escoja la pantalla negra o blanca. En negra las líneas salen blancas; en blanca, negras."},
                    {"⌨", "v7.3 Boceto como AutoCAD: cintas Draw, Modify, Dimension, Param (amarres) y UCS. Nombre en inglés y debajo en español."},
                    {"END", "Arriba la fila de referencias (Object Snaps): END, MID, CEN, INT, PER, TAN, NEA, QUA. En amarillo = prendida. □ cambia el cuadrito."},
                    {"□", "El cuadrito de selección sale arriba del dedo. Arrastre → (ventana: lo que queda adentro) o ← (captura: lo que toque). Dos dedos corren y acercan."},
                    {"7.4", "v7.4: LINE 100<90 ENTER (largo 100 a 90°, tecla <). ESC borra lo escrito; con la línea vacía cancela. ERASE sin nada escogido: toque cada cosa que quiere borrar. POLAR (15, 30, 45, 60 o 90°) va aparte de ORTHO. ZOOM: W ventana, E todo lo dibujado, A todo con el 0,0, P vista anterior."},
                    {"Front", "En 3D, la fila de vistas en inglés: Front, Back, Top, Bottom, Left, Right y SW/SE/NE/NW Iso. El nombre de la vista queda en la esquina, en azul."},
                    {"»", "Línea de comandos: RECTANG → toque la esquina y escriba 100,100 ENTER. LINE → 100,90 ENTER (largo 100 a 90°). ENTER vacío termina; otra vez repite el comando."},
                    {"▢", "Tubo hueco: RECTANG 100,100 → OFFSET 1.5 adentro → TERMINAR → toque entre los dos. O SUBTRACT: afuera, adentro. UNION junta dos figuras pegadas."},
                    {"🔢", "El mini teclado: «/» es pulgadas (1/4 = 6.35 mm, 1/4×2 = 12.7), ″ pulgadas enteras (2″ = 50.8), 1+1/2 = pulgada y media, ÷ divide. Ángulos: 0° a las 3, 90° a las 12."},
                    {"📏", "Cada cota nace con nombre (L1, L2… ángulos A1…). Úselos en fórmulas: L1 + 20, (L1 − 30) ÷ 2."},
                    {"⊕", "Amarre al 0,0: toque un lado del rectángulo, una esquina o un círculo y luego ⊕ Al 0,0. El 0,0 solo se ve un momento (no sale en pantallazos)."},
                    {"🌳", "El cajetín de abajo: la lista de operaciones. Boceto = el dibujo; Pieza = el sólido. ✏ modificar, 👁 apagar, 🗑 borrar (pregunta antes)."},
                    {"🎥📷", "REC graba la pantalla (sin sonido, se va derecho a Claude). FOTO guarda el pantallazo en Descargas/MiBarra/ChpWork/Fotos."},
                    {"💾", "Al cambiar de sección pregunta «¿Guardar cambios?». Cada 2 minutos se guarda una copia de recuperación aparte (las 3 últimas)."}},
            {   // pieza
                    {"✏", "☰ → Perfil. Escoja el plano (XY piso, XZ frente, YZ lado) y dibuje el perfil con medidas."},
                    {"⊕", "Amarre la figura al 0,0 (centro, esquina o mitad de un lado). Así llega al montaje."},
                    {"⬆", "✓ Listo → Extruir: escriba el largo (mm, fórmula o pulgadas)."},
                    {"👆", "Toque una cara de la pieza: boceto en esa cara (perforación o saliente) o color."},
                    {"🌳", "El árbol de abajo es como el de Inventor: debajo de la pieza va su boceto, su extrusión y cada perforación o saliente con su propio boceto. Toque un renglón y se abre."},
                    {"🔁", "¿Hizo un saliente y era perforación (o al revés)? Toque la operación en el árbol → 🔁 Cambiar. Usa el mismo boceto."},
                    {"🔒", "Toque una cota → 🔒 Ponerle candado: queda fija y no se cambia ni se borra hasta quitarle el candado."}},
            {   // lámina
                    {"✏", "☰ → Lámina. Dibuje la cara principal (rectángulo con ancho y alto) y toque ✓ Listo."},
                    {"📐", "v7.4: al crear la lámina sale un cuadro: ancho, alto y calibre (18 por defecto). Toque ✓ Hacer y sale de una vez en 3D. «Dibujar yo» para otra forma."},
                    {"↪", "Doblez: toque la arista, escriba el ángulo (90°, 45°…) y el largo de la pestaña."},
                    {"📄", "Desarrollo: el plano para cortar con los dobleces en punteado. PDF, DXF, WhatsApp o ✂ Enviar a Corte Láminas."}},
            {   // alucobond
                    {"▦", "☰ → Alucobond. Sale un cuadro: ancho, alto y espesor 4 o 6 mm (aluminio 0,6 + plástico + aluminio 0,6). Toque ✓ Hacer."},
                    {"4/6", "Escoja el grueso del panel: 4 o 6 mm (aluminio de 0,6 mm a lado y lado)."},
                    {"↪", "Ruteo: toque la arista y escriba el ángulo (90°, 135°…) y el alto de la pestaña (ej. 25)."},
                    {"📄", "Desarrollo: no suma ni resta (1000 + 25 + 25 = 1050). Los ruteos en V van en punteado."},
                    {"✂", "✂ Enviar a Corte Láminas: la pieza pasa sola a Alucobond 1500 × 5500."}},
            {   // casa
                    {"🏠", "☰ → Casa: rectángulo de la casa y cuartos que comparten muro."},
                    {"🚪🪟", "Puertas y ventanas: se ubican con sus cotas a lado y lado."},
                    {"🧱", "Muro suelto: para muros adicionales; toque la cota para cambiarla."},
                    {"🧊", "La vista 3D gira con las barras de abajo y de la derecha."}},
            {   // montaje
                    {"📥", "Insertar: traiga piezas de la librería."},
                    {"🟫", "v7.4: todo montaje nuevo arranca con Piso 1 de 12 000 × 8 000 × 100 (su cara de arriba en el 0). En el árbol: Boceto piso = ancho y alto; Extrusión = grueso. ⧉ Copiar hace otro piso con su propio boceto (ej. antejardín en tres pisos)."},
                    {"🔗", "v8.6 · CONSTRAIN: toque una cara de cualquiera de las dos piezas y luego la de la otra; queda en 0 o a una distancia y SE QUEDA AMARRADA. El cuadro sigue abierto hasta Cancelar. El amarre se quita solo desde Operaciones (🗑)."},
                    {"📏", "v8.6 · Dimension: en Top, Front o Right toque cerca del filo de una pieza y luego del filo de la otra; escriba la luz libre. La cota manda (tóquela para cambiarla) y solo se ve en esa vista."},
                    {"✥", "v8.6 · MOVE, COPY y ARRAY: escoja la vista (Top, Front o Right), toque la pieza, la flecha y la medida. En COPY y ARRAY la medida es la luz libre entre caras, como en el taller."},
                    {"🖨", "v8.6 · PLANO: hoja carta con vista superior, frontal, lateral e isométrica, medidas generales, sus cotas y el cajetín. Arrastre las vistas; 🔍 Detalle amplía un sitio a doble escala. Sale en PDF, PNG o WhatsApp."},
                    {"⟳", "Rotar y espejo para acomodar piezas."},
                    {"🔗", "⋮ → 🔗 Unir perfiles: escoja los que no necesitan moverse y quedan como uno solo (ej. P3). ✂ Soltar los separa otra vez."},
                    {"🖨", "⋮ → 🖨 Capas: desmarque lo que no debe salir impreso (ej. los pedazos del piso para amarrar). En pantalla se sigue viendo."},
                    {"📲", "⋮ → PDF, PNG o WhatsApp de la vista 3D, sin lo que marcó «no imprimir»."}},
            {   // gabinetes
                    {"🗄", "☰ → Gabinetes: escoja INFERIOR (entre muro y muro) o SUPERIOR (ancho y compartimientos)."},
                    {"🧊", "Arriba, 🧊 3D muestra el gabinete en 3D: un dedo lo gira y dos dedos acercan. ▭ Frente vuelve a la vista con cotas."},
                    {"↔", "Inferior: escriba la luz entre muros y acomode los módulos (2 puertas, 1 puerta, cajonero, fregadero). El mesón va encima."},
                    {"⚠", "Abajo le dice si faltan o se pasan milímetros. ↔ Ajustar el último lo cuadra con la luz."},
                    {"📋", "Despiece: tableros de 15 o 9 mm con su canto (F A I D) y los metros de canto."},
                    {"✂", "✂ A Corte: el despiece pasa solo a Corte Madera (tablero 1830 × 2440)."}},
            {   // corte
                    {"📁", "Primero escoja el proyecto en ☰ (ej. Casa José). Cada corte se guarda en la carpeta de su material: Hierro, Aluminio, Lámina, Alucobond, Madera o Vidrio."},
                    {"📏", "Corte Hierro y Corte Aluminio: arriba los perfiles (ALH-175, 38x38…) y su barra. Abajo cada pedazo con referencia, medida, cantidad y nombre. Si escribe una referencia nueva en un pedazo, aparece sola arriba. El aluminio lleva color y acabado para el pedido."},
                    {"🪟", "Corte Lámina, Alucobond, Madera y Vidrio: arriba el largo y ancho de la lámina; abajo las piezas, cada una con «Rotar» Sí o No."},
                    {"⋮", "En ⋮: calibre, grueso del disco, rotar todas y los retales del taller. Lámina: corte 0 y rotar SÍ. Madera y Alucobond: disco 4 y rotar NO. Hierro y aluminio: disco 3."},
                    {"🎨", "En el resultado cada medida tiene su color suave y debajo dice cuántas y de qué medida (4 × 300 sillar). Arriba: cuántas comprar, el aprovechamiento y los retales."},
                    {"📲", "🖨 PDF · 🖼 PNG (hoja carta) · 📲 WhatsApp manda la imagen y el PDF juntos. Todo queda en Descargas/MiBarra/ChpWork."},
                    {"🗑", "Cada fila tiene 🗑 para borrarla."}},
            {   // clósets (v8.7)
                    {"🚪", "☰ → Clósets: ➕ Clóset nuevo o toque uno guardado. Cada clóset es su archivo en la carpeta del trabajo (Madera/_closets)."},
                    {"↔", "Arriba: luz entre muro y muro, alto, fondo, tablero (15 o 18), maletero (0 = sin maletero) y zócalo."},
                    {"🧱", "Cuerpos de izquierda a derecha, cada uno con su LUZ LIBRE: colgador largo, colgador doble, entrepaños, cajonero + colgador o zapatero. Toque el nombre para cambiarlo. Abajo le dice si faltan o se pasan milímetros; ↔ Ajustar el último lo cuadra."},
                    {"🧊", "▭ Frente: el clóset con todas sus cotas. 🧊 3D: un dedo gira, dos dedos acercan. 🚪 Ver puertas / Ver por dentro."},
                    {"📋", "📋 Despiece: tableros con su canto, lo que va aparte (tubos, correderas, triplex) y DÓNDE van las bisagras y las manijas de cada puerta."},
                    {"🧾", "🧾 Materiales: tableros de 1,83 × 2,44, canto, bisagras, correderas, rieles, manijas, tubos y cuidados. Sale en PDF carta o por WhatsApp. ✂ A Corte manda el despiece a Corte Madera."}},
            {   // instalaciones (v8.7)
                    {"🚰", "☰ → Instalaciones y Tubo PVC: ➕ Instalación nueva (ej. «Casa José») o una guardada."},
                    {"🎨", "Arriba los sistemas, cada uno con su color: agua fría (azul), agua caliente (rojo), desagüe (café), eléctrica (amarillo), TV/internet (morado) y gas (naranja). Toque uno para trabajar en él."},
                    {"➕", "➕ Tramo: largo en mm (toque el nombre para cambiar el diámetro). ➕ Accesorio: codos, tees, yees, uniones, sifones, cajas… ➕ Punto: lavamanos, ducha, tomas, interruptores, lámparas, salidas de TV."},
                    {"⚡", "En la eléctrica cada tramo lleva cuántos hilos van por el tubo (fase, neutro y tierra = 3). ⚡ Cable escoge el calibre (14, 12, 10 u 8 AWG)."},
                    {"🧾", "🧾 Materiales: cuántos tubos comprar (aprovechando los pedazos), accesorios, cajas, metros de cable y las bocas para pegar con soldadura. PDF carta o WhatsApp."}},
            {   // cotizar (v8.7)
                    {"💰", "☰ → Cotizar: ➕ Cotización nueva o una guardada. Se guardan en la carpeta del trabajo / Cotizaciones."},
                    {"✍", "Cliente y trabajo arriba. Cada material en su fila: descripción, cantidad y valor de cada uno. ➕ Material agrega otra fila; 🗑 la borra."},
                    {"🚚", "Otros valores: trabajo en taller, transporte, instalación, imprevistos (%) y anticipo (50 % ya puesto)."},
                    {"🖨", "Abajo ve el TOTAL, el anticipo y el saldo. 🖨 PDF carta o 💬 WhatsApp para mandarla al cliente."}}
    };

    static void mostrar(Activity act, int seccion) {
        float d = act.getResources().getDisplayMetrics().density;
        boolean negro = Tema.negro;
        int fondo = negro ? 0xFF0D1018 : Color.WHITE, texto = negro ? Color.WHITE : Color.BLACK;
        android.app.Dialog dlg = new android.app.Dialog(act, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        LinearLayout raiz = new LinearLayout(act);
        raiz.setOrientation(LinearLayout.VERTICAL);
        raiz.setBackgroundColor(fondo);
        raiz.setPadding((int) (10 * d), (int) (10 * d), (int) (10 * d), (int) (10 * d));
        LinearLayout arriba = new LinearLayout(act);
        arriba.setGravity(Gravity.CENTER_VERTICAL);
        TextView cerrar = new TextView(act);
        cerrar.setText("⬅");
        cerrar.setTextSize(22);
        cerrar.setTextColor(Color.WHITE);
        cerrar.setGravity(Gravity.CENTER);
        GradientDrawable gc = new GradientDrawable();
        gc.setColor(0xFF37474F);
        gc.setCornerRadius(9 * d);
        cerrar.setBackground(gc);
        cerrar.setOnClickListener(v -> dlg.dismiss());
        arriba.addView(cerrar, new LinearLayout.LayoutParams((int) (52 * d), (int) (46 * d)));
        TextView t = new TextView(act);
        t.setText(TITULOS[seccion] + " · Tutorial\n" + InventorActivity.VERSION);
        t.setTextColor(0xFFFFB300);
        t.setTextSize(17);
        t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        t.setPadding((int) (10 * d), 0, 0, 0);
        arriba.addView(t);
        raiz.addView(arriba);
        LinearLayout l = new LinearLayout(act);
        l.setOrientation(LinearLayout.VERTICAL);
        ScrollView sv = new ScrollView(act);
        sv.addView(l);
        raiz.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));
        String[][] pasos = PASOS[seccion];
        for (int i = 0; i < pasos.length; i++) {
            LinearLayout tarjeta = new LinearLayout(act);
            tarjeta.setOrientation(LinearLayout.VERTICAL);
            tarjeta.setPadding((int) (12 * d), (int) (10 * d), (int) (12 * d), (int) (12 * d));
            GradientDrawable gt = new GradientDrawable();
            gt.setColor(fondo);
            gt.setStroke((int) (2 * d), texto);
            gt.setCornerRadius(12 * d);
            tarjeta.setBackground(gt);
            // imagen arriba: el pantallazo real si ya existe; si no, el ícono del paso
            android.graphics.Bitmap bm = null;
            try (java.io.InputStream in = act.getAssets().open("tutorial/" + CLAVES[seccion] + "_" + (i + 1) + ".png")) { bm = android.graphics.BitmapFactory.decodeStream(in); }
            catch (Exception ignored) { }
            if (bm != null) {
                ImageView iv = new ImageView(act);
                iv.setImageBitmap(bm);
                iv.setAdjustViewBounds(true);
                tarjeta.addView(iv, new LinearLayout.LayoutParams(-1, -2));
            } else {
                TextView ic = new TextView(act);
                ic.setText(pasos[i][0]);
                ic.setTextSize(40);
                ic.setGravity(Gravity.CENTER);
                GradientDrawable gi = new GradientDrawable();
                gi.setColor(negro ? 0xFF1C2430 : 0xFFF3E5D8);
                gi.setCornerRadius(10 * d);
                ic.setBackground(gi);
                tarjeta.addView(ic, new LinearLayout.LayoutParams(-1, (int) (110 * d)));
            }
            TextView ex = new TextView(act);
            ex.setText("Paso " + (i + 1) + ". " + pasos[i][1]);
            ex.setTextColor(texto);
            ex.setTextSize(16);
            ex.setPadding(0, (int) (8 * d), 0, 0);
            tarjeta.addView(ex);
            LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-1, -2);
            tp.topMargin = (int) (12 * d);
            l.addView(tarjeta, tp);
        }
        dlg.setContentView(raiz);
        dlg.show();
    }
}
