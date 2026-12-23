package fr.citizen.chargement;

import net.neoforged.fml.loading.FMLConfig;
import net.neoforged.neoforgespi.earlywindow.GraphicsBootstrapper;

/** Sélectionne la fenêtre Citizen avant que NeoForge ne lise son réglage. */
public final class Amorce implements GraphicsBootstrapper {
    static final String NOM = "citizenchargement";

    @Override
    public String name() {
        return NOM;
    }

    @Override
    public void bootstrap(String[] arguments) {
        FMLConfig.updateConfig(FMLConfig.ConfigValue.EARLY_WINDOW_PROVIDER, NOM);
    }
}
