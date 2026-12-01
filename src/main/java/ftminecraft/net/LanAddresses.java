package ftminecraft.net;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Les adresses de cet ordinateur sur le réseau local, à donner aux autres joueurs pour --connect. */
public final class LanAddresses {

    private LanAddresses() {}

    /** Une ligne par adresse IPv4 utilisable. */
    public static List<String> describe() {
        List<String> lines = new ArrayList<>();
        try {
            for (NetworkInterface net : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!net.isUp() || net.isLoopback() || net.isVirtual()) {
                    continue;
                }
                for (InetAddress address : Collections.list(net.getInetAddresses())) {
                    if (address instanceof Inet4Address && !address.isLinkLocalAddress()) {
                        lines.add(address.getHostAddress() + " (" + net.getDisplayName() + ")");
                    }
                }
            }
        } catch (SocketException e) {
            lines.add("inconnue (" + e.getMessage() + ")");
        }
        return lines;
    }
}
