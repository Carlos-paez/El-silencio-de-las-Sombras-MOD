package com.elsilente.network;

/**
 * Puente servidor -> cliente para los paquetes de red (Punto 5 de REVISION.md).
 *
 * Los paquetes viven en codigo comun, asi que tambien se cargan en un servidor
 * dedicado: no pueden importar nada de {@code com.elsilente.client} o el
 * servidor reventaria con {@code NoClassDefFoundError} en cuanto el efecto
 * dejase de ser una constante de compilacion. Por eso el cliente instala aqui
 * su implementacion ({@code ClientSetup.onClientSetup}) y los paquetes solo
 * hablan con esta interfaz, que no menciona ninguna clase de cliente.
 *
 * En un servidor dedicado el sink es {@code null}: las llamadas se ignoran y
 * las clases de cliente nunca se cargan.
 */
public final class ClientPacketBridge {

    /** Implementacion cliente de los efectos que disparan los paquetes. */
    public interface Sink {

        /** Overlay de pesadilla durante {@code durationTicks} ticks. */
        void nightmareFlash(int durationTicks);

        /** Nuevo nivel de presencia (0-100) del jugador local. */
        void presence(int level);
    }

    private static Sink sink;

    private ClientPacketBridge() {
    }

    /** Lo llama el cliente al arrancar; en servidor dedicado nunca se invoca. */
    public static void install(Sink implementation) {
        sink = implementation;
    }

    public static void nightmareFlash(int durationTicks) {
        if (sink != null) {
            sink.nightmareFlash(durationTicks);
        }
    }

    public static void presence(int level) {
        if (sink != null) {
            sink.presence(level);
        }
    }
}
