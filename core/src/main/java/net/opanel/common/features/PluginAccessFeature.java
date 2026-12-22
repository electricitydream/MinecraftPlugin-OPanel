package net.opanel.common.features;

/**
 * Platform hook that lets integrations resolve the class loader of a loaded server plugin,
 * so they can call that plugin's API through reflection without compile-time dependencies.
 */
public interface PluginAccessFeature {
    /**
     * Returns the class loader of the loaded server plugin whose id or name matches
     * (case-insensitive), or null when the plugin is not loaded.
     */
    ClassLoader getPluginClassLoader(String pluginName);
}
