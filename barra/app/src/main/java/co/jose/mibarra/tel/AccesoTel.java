package co.jose.mibarra.tel;

import android.accessibilityservice.AccessibilityService;
import android.view.accessibility.AccessibilityEvent;

/**
 * Versión 59: Accesibilidad propia de ChpTeléfono. No hace nada: solo está para que Android
 * deje usar el micrófono durante la llamada (grabación en altavoz). No lee la pantalla ni gasta batería.
 */
public class AccesoTel extends AccessibilityService {
    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {}

    @Override
    public void onInterrupt() {}
}
