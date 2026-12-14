package corvid.feature;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Port forwarding on the home router with UPnP (as the Lan UPNP mod does): finds the router by SSDP, then asks its
 * WANIPConnection (or WANPPPConnection) service to forward a TCP port to this computer and for the public address.
 */
public final class Upnp {
    private final String control, service, localIp;

    private Upnp(String control, String service, String localIp) {
        this.control = control;
        this.service = service;
        this.localIp = localIp;
    }

    /** The router, or null when none answers within two seconds. */
    public static Upnp find() throws java.io.IOException {
        String search = "M-SEARCH * HTTP/1.1\r\nHOST: 239.255.255.250:1900\r\nST: urn:schemas-upnp-org:device:InternetGatewayDevice:1\r\n"
                + "MAN: \"ssdp:discover\"\r\nMX: 2\r\n\r\n";
        try (DatagramSocket socket = new DatagramSocket()) {
            socket.setSoTimeout(2500);
            byte[] out = search.getBytes(StandardCharsets.US_ASCII);
            socket.send(new DatagramPacket(out, out.length, InetAddress.getByName("239.255.255.250"), 1900));
            byte[] buffer = new byte[2048];
            long end = System.currentTimeMillis() + 2500;
            while (System.currentTimeMillis() < end) {
                DatagramPacket answer = new DatagramPacket(buffer, buffer.length);
                try {
                    socket.receive(answer);
                } catch (SocketTimeoutException e) {
                    return null;
                }
                Matcher location = Pattern.compile("(?im)^location:\\s*(\\S+)").matcher(new String(buffer, 0, answer.getLength(),
                        StandardCharsets.US_ASCII));
                if (location.find()) {
                    Upnp router = describe(location.group(1));
                    if (router != null) {
                        return router;
                    }
                }
            }
        }
        return null;
    }

    private static Upnp describe(String location) throws java.io.IOException {
        URL url = new URL(location);
        String xml = new String(read(url.openConnection().getInputStream()), StandardCharsets.UTF_8);
        Matcher m = Pattern.compile("(?s)<service>.*?<serviceType>(urn:schemas-upnp-org:service:WAN(?:IP|PPP)Connection:\\d)</serviceType>"
                + ".*?<controlURL>([^<]+)</controlURL>.*?</service>").matcher(xml);
        if (!m.find()) {
            return null;
        }
        String localIp;
        try (Socket probe = new Socket()) {
            probe.connect(new InetSocketAddress(url.getHost(), url.getPort() < 0 ? 80 : url.getPort()), 2000);
            localIp = probe.getLocalAddress().getHostAddress();
        }
        return new Upnp(new URL(url, m.group(2).trim()).toString(), m.group(1), localIp);
    }

    private static byte[] read(InputStream in) throws java.io.IOException {
        try (InputStream s = in) {
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            byte[] chunk = new byte[8192];
            for (int n; (n = s.read(chunk)) > 0 && buffer.size() < 1 << 20;) {
                buffer.write(chunk, 0, n);
            }
            return buffer.toByteArray();
        }
    }

    private String call(String action, String args) throws java.io.IOException {
        String body = "<?xml version=\"1.0\"?><s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\" "
                + "s:encodingStyle=\"http://schemas.xmlsoap.org/soap/encoding/\"><s:Body><u:" + action + " xmlns:u=\"" + service + "\">"
                + args + "</u:" + action + "></s:Body></s:Envelope>";
        HttpURLConnection c = (HttpURLConnection) new URL(control).openConnection();
        c.setConnectTimeout(3000);
        c.setReadTimeout(5000);
        c.setRequestMethod("POST");
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type", "text/xml; charset=\"utf-8\"");
        c.setRequestProperty("SOAPAction", "\"" + service + "#" + action + "\"");
        try (OutputStream out = c.getOutputStream()) {
            out.write(body.getBytes(StandardCharsets.UTF_8));
        }
        if (c.getResponseCode() != 200) {
            throw new java.io.IOException(action + " answered " + c.getResponseCode());
        }
        return new String(read(c.getInputStream()), StandardCharsets.UTF_8);
    }

    public void open(int port) throws java.io.IOException {
        call("AddPortMapping", "<NewRemoteHost></NewRemoteHost><NewExternalPort>" + port + "</NewExternalPort><NewProtocol>TCP</NewProtocol>"
                + "<NewInternalPort>" + port + "</NewInternalPort><NewInternalClient>" + localIp + "</NewInternalClient>"
                + "<NewEnabled>1</NewEnabled><NewPortMappingDescription>Corvid world</NewPortMappingDescription><NewLeaseDuration>0</NewLeaseDuration>");
    }

    public void close(int port) throws java.io.IOException {
        call("DeletePortMapping", "<NewRemoteHost></NewRemoteHost><NewExternalPort>" + port + "</NewExternalPort><NewProtocol>TCP</NewProtocol>");
    }

    public String publicIp() throws java.io.IOException {
        Matcher m = Pattern.compile("<NewExternalIPAddress>([^<]*)</NewExternalIPAddress>").matcher(call("GetExternalIPAddress", ""));
        return m.find() ? m.group(1).trim() : null;
    }

    /** True for addresses friends on the internet cannot reach: private ranges and carrier-grade NAT (100.64.0.0/10). */
    public static boolean unreachable(String ip) {
        return ip == null || ip.isEmpty() || ip.startsWith("10.") || ip.startsWith("192.168.") || ip.startsWith("0.")
                || ip.matches("172\\.(1[6-9]|2\\d|3[01])\\..*") || ip.matches("100\\.(6[4-9]|[7-9]\\d|1[01]\\d|12[0-7])\\..*");
    }
}
