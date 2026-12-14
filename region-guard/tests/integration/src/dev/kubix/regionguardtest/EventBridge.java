package dev.kubix.regionguardtest;

import org.powernukkitx.event.Event;
import org.powernukkitx.event.EventHandler;
import org.powernukkitx.event.Listener;
import org.powernukkitx.plugin.PluginBase;
import org.powernukkitx.plugin.PluginManager;
import org.powernukkitx.utils.EventException;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * Registers event handlers without PluginManager.registerEvents(Listener, Plugin).
 *
 * registerEvents creates the handler class through ClassLoader.defineClass, which
 * is inaccessible on Java 17+ unless the JVM runs with
 * --add-opens java.base/java.lang=ALL-UNNAMED. Hosting panels often expose no way
 * to change the launch command, so this bridge registers each @EventHandler method
 * explicitly through PluginManager.registerEvent instead. Priorities and
 * ignoreCancelled keep working: the cancellation filter lives in RegisteredListener.
 */
final class EventBridge {
    private EventBridge() {
    }

    static void register(PluginBase plugin, Listener listener) {
        PluginManager manager = plugin.getServer().getPluginManager();
        Set<Method> methods = new HashSet<>();
        Collections.addAll(methods, listener.getClass().getMethods());
        Collections.addAll(methods, listener.getClass().getDeclaredMethods());
        int registered = 0;
        for (Method method : methods) {
            EventHandler handler = method.getAnnotation(EventHandler.class);
            if (handler == null || method.isBridge() || method.isSynthetic()) {
                continue;
            }
            if (method.getParameterCount() != 1) {
                plugin.getLogger().warning("Handler " + method.getName()
                        + " skipped: exactly one event parameter required.");
                continue;
            }
            Class<?> type = method.getParameterTypes()[0];
            if (!Event.class.isAssignableFrom(type)) {
                plugin.getLogger().warning("Handler " + method.getName()
                        + " skipped: parameter is not an event.");
                continue;
            }
            method.setAccessible(true);
            Class<? extends Event> eventClass = type.asSubclass(Event.class);
            manager.registerEvent(eventClass, listener, handler.priority(), (target, event) -> {
                try {
                    method.invoke(target, event);
                } catch (InvocationTargetException exception) {
                    Throwable cause = exception.getCause() == null ? exception : exception.getCause();
                    throw new EventException(cause);
                } catch (ReflectiveOperationException exception) {
                    throw new EventException(exception);
                }
            }, plugin, handler.ignoreCancelled());
            registered++;
        }
        plugin.getLogger().info("Event handlers registered: " + registered);
    }
}
