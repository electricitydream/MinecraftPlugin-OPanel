package net.opanel.velocity_bootstrap;

/**
 * Placeholder companion plugin for Velocity.
 *
 * <p>Velocity has no explicit plugin load priority. It sorts plugin candidates by id first and
 * then walks the dependency graph depth-first, emitting a plugin right after its dependencies.
 * This plugin uses an id that sorts before regular plugin ids and declares a required dependency
 * on {@code opanel}, so the walk emits OPanel at the very front of the load order.
 */
public class Main {
}
