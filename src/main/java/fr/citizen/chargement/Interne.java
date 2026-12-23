package fr.citizen.chargement;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import net.neoforged.fml.earlydisplay.DisplayWindow;
import net.neoforged.fml.earlydisplay.EarlyFramebuffer;
import net.neoforged.fml.earlydisplay.RenderElement;

/** Accès aux parties privées de la fenêtre NeoForge. */
final class Interne {
    private final DisplayWindow fenetre;
    private final Method image;
    private final Constructor<EarlyFramebuffer> surface;

    Interne(DisplayWindow fenetre) throws ReflectiveOperationException {
        this.fenetre = fenetre;
        this.image = DisplayWindow.class.getDeclaredMethod("renderThreadFunc");
        this.image.setAccessible(true);
        this.surface = EarlyFramebuffer.class.getDeclaredConstructor(RenderElement.DisplayContext.class);
        this.surface.setAccessible(true);
    }

    @SuppressWarnings("unchecked")
    <T> T lire(String nom) throws ReflectiveOperationException {
        return (T) champ(nom).get(fenetre);
    }

    void ecrire(String nom, Object valeur) throws ReflectiveOperationException {
        champ(nom).set(fenetre, valeur);
    }

    void dessinerImage() throws ReflectiveOperationException {
        image.invoke(fenetre);
    }

    EarlyFramebuffer nouvelleSurface(RenderElement.DisplayContext ctx) throws ReflectiveOperationException {
        return surface.newInstance(ctx);
    }

    private static Field champ(String nom) throws ReflectiveOperationException {
        Field f = DisplayWindow.class.getDeclaredField(nom);
        f.setAccessible(true);
        return f;
    }
}
