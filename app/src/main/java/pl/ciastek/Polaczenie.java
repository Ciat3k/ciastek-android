package pl.ciastek;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import javax.crypto.Mac;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/** Zaszyfrowane połączenie z Ciastkiem na komputerze w domowej sieci. Druga strona to laczenie.py. Bez Androida. */
final class Polaczenie {
    static final int PORT = 47811, PORT_SZUKANIA = 47812;
    private static final String ZNAKI = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";
    private static final SecureRandom LOS = new SecureRandom();
    private final byte[] szyfrPc, podpisPc, szyfrTel, podpisTel, szukanie;
    volatile String adres = "";

    static String czystyKod(String kod) {
        StringBuilder b = new StringBuilder();
        for (char z : kod.toUpperCase(java.util.Locale.ROOT).toCharArray()) if (ZNAKI.indexOf(z) >= 0) b.append(z);
        return b.toString();
    }

    Polaczenie(String kod) throws GeneralSecurityException {
        byte[] g = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(new PBEKeySpec(czystyKod(kod).toCharArray(),
                "ciastek-parowanie-1".getBytes(StandardCharsets.UTF_8), 200_000, 256)).getEncoded();
        szyfrPc = hmac(g, "szyfr-do-pc".getBytes(StandardCharsets.UTF_8));
        podpisPc = hmac(g, "podpis-do-pc".getBytes(StandardCharsets.UTF_8));
        szyfrTel = hmac(g, "szyfr-do-tel".getBytes(StandardCharsets.UTF_8));
        podpisTel = hmac(g, "podpis-do-tel".getBytes(StandardCharsets.UTF_8));
        szukanie = hmac(g, "szukanie".getBytes(StandardCharsets.UTF_8));
    }

    private static byte[] hmac(byte[] klucz, byte[]... co) throws GeneralSecurityException {
        Mac m = Mac.getInstance("HmacSHA256");
        m.init(new SecretKeySpec(klucz, "HmacSHA256"));
        for (byte[] b : co) m.update(b);
        return m.doFinal();
    }

    private static byte[] szyfruj(byte[] klucz, byte[] losowe, byte[] co) throws GeneralSecurityException {
        byte[] w = co.clone();
        for (int i = 0; i * 32 < w.length; i++) {
            byte[] s = hmac(klucz, losowe, new byte[]{(byte) (i >> 24), (byte) (i >> 16), (byte) (i >> 8), (byte) i});
            for (int j = 0; j < 32 && i * 32 + j < w.length; j++) w[i * 32 + j] ^= s[j];
        }
        return w;
    }

    /** Wysyła JSON i zwraca odpowiedź JSON. */
    synchronized String wyslij(String json, int limitMs) throws IOException {
        if (adres.isEmpty() && !znajdz()) throw new IOException("Nie widzę komputera w tej sieci");
        try {
            return raz(json, limitMs);
        } catch (java.net.ConnectException | java.net.NoRouteToHostException | SocketTimeoutException e) {
            if (e instanceof SocketTimeoutException && !String.valueOf(e.getMessage()).contains("connect")) throw e;
            if (!znajdz()) throw e;                                  // router dał komputerowi inny adres
            return raz(json, limitMs);
        }
    }

    private String raz(String json, int limitMs) throws IOException {
        try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress(adres, PORT), 2500);
            s.setSoTimeout(limitMs);
            byte[] losowe = new byte[16];
            LOS.nextBytes(losowe);
            byte[] szyfr = szyfruj(szyfrPc, losowe, json.getBytes(StandardCharsets.UTF_8)), podpis = hmac(podpisPc, losowe, szyfr);
            DataOutputStream o = new DataOutputStream(s.getOutputStream());
            o.writeInt(48 + szyfr.length);
            o.write(losowe);
            o.write(szyfr);
            o.write(podpis);
            o.flush();
            DataInputStream in = new DataInputStream(s.getInputStream());
            int ile;
            try {
                ile = in.readInt();
            } catch (java.io.EOFException e) {
                throw new IOException("Komputer odrzucił połączenie. Sprawdź kod i godzinę w telefonie");
            }
            if (ile < 50 || ile > 2_000_000) throw new IOException("Zła odpowiedź komputera");
            byte[] r = new byte[ile];
            in.readFully(r);
            byte[] l2 = Arrays.copyOf(r, 16), s2 = Arrays.copyOfRange(r, 16, ile - 32);
            // Podpis obejmuje losowe bajty pytania, więc starej odpowiedzi nie da się podłożyć
            if (!MessageDigest.isEqual(hmac(podpisTel, losowe, l2, s2), Arrays.copyOfRange(r, ile - 32, ile))) throw new IOException("Odpowiedź ma zły podpis");
            return new String(szyfruj(szyfrTel, l2, s2), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException e) {
            throw new IOException(e);
        }
    }

    /** Pyta całą sieć, gdzie jest komputer z tym samym kodem. */
    boolean znajdz() {
        try (DatagramSocket s = new DatagramSocket()) {
            s.setBroadcast(true);
            s.setSoTimeout(400);
            byte[] losowe = new byte[16];
            LOS.nextBytes(losowe);
            byte[] pytanie = zlacz(losowe, hmac(szukanie, "kto".getBytes(StandardCharsets.UTF_8), losowe)), ma = hmac(szukanie, "ja".getBytes(StandardCharsets.UTF_8), losowe);
            for (int i = 0; i < 4; i++) {
                for (InetAddress a : rozgloszenia()) try {
                    s.send(new DatagramPacket(pytanie, pytanie.length, a, PORT_SZUKANIA));
                } catch (IOException ignored) { /* ta karta sieciowa nie rozgłasza */ }
                try {
                    DatagramPacket p = new DatagramPacket(new byte[64], 64);
                    s.receive(p);
                    if (p.getLength() == 32 && MessageDigest.isEqual(ma, Arrays.copyOf(p.getData(), 32))) {
                        adres = p.getAddress().getHostAddress();
                        return true;
                    }
                } catch (SocketTimeoutException ignored) { /* pyta jeszcze raz */ }
            }
        } catch (IOException | GeneralSecurityException e) {
            return false;
        }
        return false;
    }

    private static List<InetAddress> rozgloszenia() throws IOException {
        List<InetAddress> l = new ArrayList<>();
        l.add(InetAddress.getByName("255.255.255.255"));
        for (java.net.NetworkInterface n : java.util.Collections.list(java.net.NetworkInterface.getNetworkInterfaces()))
            if (n.isUp()) for (java.net.InterfaceAddress a : n.getInterfaceAddresses()) if (a.getBroadcast() != null) l.add(a.getBroadcast());
        return l;
    }

    private static byte[] zlacz(byte[] a, byte[] b) {
        byte[] w = Arrays.copyOf(a, a.length + b.length);
        System.arraycopy(b, 0, w, a.length, b.length);
        return w;
    }

    /** Budzi komputer przez sieć, jeśli ma to włączone w BIOS-ie. */
    static void obudz(String mac) throws IOException {
        String[] c = mac.split(":");
        if (c.length != 6) throw new IOException("Nie znam adresu komputera");
        byte[] p = new byte[102];
        Arrays.fill(p, 0, 6, (byte) 255);
        for (int i = 6; i < 102; i++) p[i] = (byte) Integer.parseInt(c[i % 6], 16);
        try (DatagramSocket s = new DatagramSocket()) {
            s.setBroadcast(true);
            for (InetAddress a : rozgloszenia()) try {
                s.send(new DatagramPacket(p, p.length, a, 9));
            } catch (IOException ignored) { /* ta karta sieciowa nie rozgłasza */ }
        }
    }

    /** Łączy dwie listy zmieniane osobno. baza = stan po ostatnim łączeniu, więc usunięte rzeczy nie wracają. */
    static List<String> polacz(List<String> baza, List<String> tu, List<String> tam) {
        Set<String> b = new LinkedHashSet<>(baza), w = new LinkedHashSet<>();
        for (String s : tam) if (tu.contains(s) || !b.contains(s)) w.add(s);
        for (String s : tu) if (!b.contains(s)) w.add(s);
        return new ArrayList<>(w);
    }

    /** Zapis list z datą na początku ("30.12.2026 13:00: ..."), od najstarszej. */
    static List<String> poDacie(List<String> l) {
        List<String> w = new ArrayList<>(l);
        w.sort(java.util.Comparator.comparing(Polaczenie::data));
        return w;
    }

    private static String data(String s) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("^(\\d{1,2})\\.(\\d{2})\\.(\\d{4})(?: (\\d{2}:\\d{2}))?").matcher(s);
        return m.find() ? m.group(3) + m.group(2) + (m.group(1).length() == 1 ? "0" : "") + m.group(1) + (m.group(4) == null ? "" : m.group(4)) : "";
    }
}
