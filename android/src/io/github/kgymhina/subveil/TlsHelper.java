package io.github.kgymhina.subveil;

import android.content.Context;
import android.util.Base64;
import android.util.Log;

import com.chaquo.python.Python;
import com.chaquo.python.android.AndroidPlatform;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.cert.Certificate;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;

import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLServerSocketFactory;

/** Builds and caches a local self-signed TLS SSLServerSocketFactory for HTTPS access. */
final class TlsHelper {
    private static final String TAG = "Subveil";
    private static final long RENEW_MARGIN_MS = 30L * 24 * 60 * 60 * 1000;

    private TlsHelper() {}

    /** Wi-Fi and Ethernet IPv4 addresses first. */
    static List<String> localIps() {
        List<String> preferred = new ArrayList<>();
        List<String> other = new ArrayList<>();
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback()) continue;
                boolean lan = ni.getName().startsWith("wlan") || ni.getName().startsWith("eth");
                for (InetAddress a : Collections.list(ni.getInetAddresses())) {
                    if (a instanceof Inet4Address) (lan ? preferred : other).add(a.getHostAddress());
                }
            }
        } catch (Exception ignored) {
        }
        preferred.addAll(other);
        return preferred;
    }

    static SSLServerSocketFactory createServerSocketFactory(Context context) throws Exception {
        Context app = context.getApplicationContext();
        List<String> ips = localIps();
        List<String> sorted = new ArrayList<>(ips);
        Collections.sort(sorted);
        String ipSig = String.join(",", sorted);

        File dir = app.getFilesDir();
        File keyFile = new File(dir, "tls_key.der");
        File certFile = new File(dir, "tls_cert.der");
        File ipsFile = new File(dir, "tls_ips.txt");

        byte[] keyDer = null;
        byte[] certDer = null;

        if (keyFile.isFile() && certFile.isFile() && ipsFile.isFile()) {
            try {
                String savedSig = new String(readAll(ipsFile), StandardCharsets.UTF_8).trim();
                if (savedSig.equals(ipSig)) {
                    byte[] cBytes = readAll(certFile);
                    X509Certificate cert = parseCert(cBytes);
                    Date minValid = new Date(System.currentTimeMillis() + RENEW_MARGIN_MS);
                    if (cert.getNotAfter().after(minValid)) {
                        keyDer = readAll(keyFile);
                        certDer = cBytes;
                    }
                }
            } catch (Exception e) {
                Log.w(TAG, "Cached TLS cert invalid, regenerating", e);
            }
        }

        if (keyDer == null || certDer == null) {
            Log.i(TAG, "Generating local TLS certificate for IPs: " + ipSig);
            synchronized (Python.class) {
                if (!Python.isStarted()) Python.start(new AndroidPlatform(app));
            }
            JSONArray ipArr = new JSONArray();
            for (String ip : sorted) ipArr.put(ip);
            String jsonStr = Python.getInstance()
                    .getModule("subveil_tls")
                    .callAttr("generate_cert", ipArr.toString())
                    .toString();
            JSONObject obj = new JSONObject(jsonStr);
            keyDer = Base64.decode(obj.getString("key_b64"), Base64.DEFAULT);
            certDer = Base64.decode(obj.getString("cert_b64"), Base64.DEFAULT);

            writeAll(keyFile, keyDer);
            writeAll(certFile, certDer);
            writeAll(ipsFile, ipSig.getBytes(StandardCharsets.UTF_8));
        }

        PrivateKey privateKey = KeyFactory.getInstance("EC").generatePrivate(new PKCS8EncodedKeySpec(keyDer));
        X509Certificate cert = parseCert(certDer);

        KeyStore ks = KeyStore.getInstance(KeyStore.getDefaultType());
        ks.load(null, null);
        char[] pass = "subveil".toCharArray();
        ks.setKeyEntry("server", privateKey, pass, new Certificate[]{cert});

        KeyManagerFactory kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        kmf.init(ks, pass);

        SSLContext ssl = SSLContext.getInstance("TLS");
        ssl.init(kmf.getKeyManagers(), null, null);
        return ssl.getServerSocketFactory();
    }

    private static X509Certificate parseCert(byte[] der) throws Exception {
        return (X509Certificate) CertificateFactory.getInstance("X.509")
                .generateCertificate(new ByteArrayInputStream(der));
    }

    private static byte[] readAll(File f) throws Exception {
        byte[] out = new byte[(int) f.length()];
        try (FileInputStream in = new FileInputStream(f)) {
            int off = 0;
            while (off < out.length) {
                int n = in.read(out, off, out.length - off);
                if (n < 0) break;
                off += n;
            }
        }
        return out;
    }

    private static void writeAll(File f, byte[] data) throws Exception {
        try (FileOutputStream out = new FileOutputStream(f)) {
            out.write(data);
        }
    }
}
