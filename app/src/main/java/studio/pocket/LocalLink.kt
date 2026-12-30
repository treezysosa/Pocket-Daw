package studio.pocket

import android.content.Context
import android.net.nsd.*
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.*
import java.net.*
import java.security.*
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.*
import javax.net.ssl.*
import javax.security.auth.x500.X500Principal

private const val SERVICE="_psdaw._tcp."
private const val LIMIT=2L*1024*1024*1024
private val base64=Base64.getUrlEncoder().withoutPadding()
private fun pin(cert:X509Certificate)=MessageDigest.getInstance("SHA-256").digest(cert.encoded)

data class Invitation(val address:String,val port:Int,val key:String) {
    val code get()="PS1/$address/$port/$key"
    val host get()=InetAddress.getByName(address)
    init {
        require(address.matches(Regex("[0-9]{1,3}(\\.[0-9]{1,3}){3}")) && port in 1024..65535)
        require(host.isSiteLocalAddress || host.isLoopbackAddress) { "Use a private IPv4 network" }
        require(key.length==64 && Base64.getUrlDecoder().decode(key).size==48) { "Invalid pairing key" }
    }
    companion object {
        fun parse(value:String):Invitation {
            val s=value.trim().split('/')
            require(s.size==4 && s.first()=="PS1") { "Invalid pairing invitation" }
            return Invitation(s[1],s[2].toInt(),s[3])
        }
    }
}

fun localAddress():InetAddress=Collections.list(NetworkInterface.getNetworkInterfaces())
    .filter { it.isUp && !it.isLoopback }.flatMap { Collections.list(it.inetAddresses) }
    .firstOrNull { it is Inet4Address && it.isSiteLocalAddress }
    ?: error("Connect to a private Wi-Fi network")

// Android KeyStore owns the temporary TLS signing key. Only its public certificate
// fingerprint and a one-use access token appear in the private invitation.
private class Identity: X509ExtendedKeyManager(),Closeable {
    private val alias="pocket-transfer-"+UUID.randomUUID()
    private val store=KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    init {
        val gen=KeyPairGenerator.getInstance("EC","AndroidKeyStore")
        gen.initialize(KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY)
            // Conscrypt signs the already hashed TLS transcript using NONEwithECDSA.
            .setDigests(KeyProperties.DIGEST_NONE,KeyProperties.DIGEST_SHA256,KeyProperties.DIGEST_SHA384,KeyProperties.DIGEST_SHA512)
            .setCertificateSubject(X500Principal("CN=Pocket Transfer")).build())
        gen.generateKeyPair()
    }
    val cert=store.getCertificate(alias) as X509Certificate
    override fun getPrivateKey(name:String?)=if(name==alias) store.getKey(alias,null) as PrivateKey else null
    override fun getCertificateChain(name:String?)=if(name==alias) arrayOf(cert) else null
    override fun getClientAliases(type:String?,issuers:Array<out Principal>?)=null
    override fun chooseClientAlias(types:Array<out String>?,issuers:Array<out Principal>?,socket:Socket?)=null
    override fun getServerAliases(type:String?,issuers:Array<out Principal>?)=if(type=="EC") arrayOf(alias) else null
    override fun chooseServerAlias(type:String?,issuers:Array<out Principal>?,socket:Socket?)=if(type=="EC") alias else null
    override fun chooseEngineServerAlias(type:String?,issuers:Array<out Principal>?,engine:SSLEngine?)=if(type=="EC") alias else null
    override fun close()=store.deleteEntry(alias)
}

private class Pinned(private val fingerprint:ByteArray):X509TrustManager {
    override fun getAcceptedIssuers()=emptyArray<X509Certificate>()
    override fun checkClientTrusted(chain:Array<X509Certificate>,authType:String) { throw CertificateException() }
    override fun checkServerTrusted(chain:Array<X509Certificate>,authType:String) {
        if(chain.isEmpty() || !MessageDigest.isEqual(fingerprint,pin(chain[0]))) throw CertificateException("Wrong sender")
        chain[0].checkValidity()
    }
}

class LocalLink:Closeable {
    @Volatile private var listener:ServerSocket?=null
    @Volatile private var socket:Socket?=null
    @Volatile private var stopped=false
    override fun close() {
        stopped=true
        runCatching { listener?.close() }
        runCatching { socket?.close() }
    }
    private fun copy(input:InputStream,out:OutputStream,size:Long,progress:(Double)->Unit):ByteArray {
        require(size in 1..LIMIT) { "Transfer limit is 2 GiB" }
        val hash=MessageDigest.getInstance("SHA-256")
        val buf=ByteArray(65536)
        var total=0L
        while(total<size) {
            check(!stopped) { "Transfer cancelled" }
            val n=input.read(buf,0,minOf(size-total,buf.size.toLong()).toInt())
            check(n>0) { "Incomplete transfer" }
            hash.update(buf,0,n)
            out.write(buf,0,n)
            total+=n
            progress(total.toDouble()/size)
        }
        return hash.digest()
    }
    fun send(file:File,bind:InetAddress,ready:(Invitation)->Unit,progress:(Double)->Unit) {
        require(file.length() in 1..LIMIT)
        Identity().use { identity ->
            val tls=SSLContext.getInstance("TLS").apply { init(arrayOf(identity),null,null) }
            val token=ByteArray(16).also { SecureRandom().nextBytes(it) }
            (tls.serverSocketFactory.createServerSocket(0,1,bind) as SSLServerSocket).use { server ->
                listener=server
                server.enabledProtocols=arrayOf("TLSv1.3")
                server.soTimeout=120000
                check(!stopped)
                ready(Invitation(requireNotNull(bind.hostAddress),server.localPort,base64.encodeToString(pin(identity.cert)+token)))
                (server.accept() as SSLSocket).use { s ->
                    socket=s
                    s.soTimeout=20000
                    s.startHandshake()
                    val input=DataInputStream(s.inputStream)
                    val out=DataOutputStream(s.outputStream.buffered())
                    val proof=ByteArray(16).also { input.readFully(it) }
                    check(MessageDigest.isEqual(proof,token)) { "Unauthorized receiver" }
                    val size=file.length()
                    out.writeLong(size)
                    val digest=file.inputStream().use { copy(it,out,size,progress) }
                    out.write(digest); out.flush()
                    check(input.readInt()==0x505331) { "Receiver did not verify the file" }
                }
            }
        }
    }
    fun receive(invite:Invitation,file:File,progress:(Double)->Unit) {
        val secret=Base64.getUrlDecoder().decode(invite.key)
        val tls=SSLContext.getInstance("TLS").apply { init(null,arrayOf(Pinned(secret.copyOf(32))),null) }
        (tls.socketFactory.createSocket() as SSLSocket).use { s ->
            socket=s
            check(!stopped)
            s.enabledProtocols=arrayOf("TLSv1.3")
            s.connect(InetSocketAddress(invite.host,invite.port),10000)
            s.soTimeout=20000
            s.startHandshake()
            val out=DataOutputStream(s.outputStream)
            out.write(secret,32,16); out.flush()
            val input=DataInputStream(s.inputStream.buffered())
            val size=input.readLong()
            val hash=file.outputStream().buffered().use { copy(input,it,size,progress) }
            val expected=ByteArray(32).also { input.readFully(it) }
            check(MessageDigest.isEqual(hash,expected)) { "Transfer checksum mismatch" }
            out.writeInt(0x505331); out.flush()
        }
    }
}

@Suppress("DEPRECATION")
class Discovery(context:Context):Closeable {
    private val manager=context.getSystemService(NsdManager::class.java)
    private var registration:NsdManager.RegistrationListener?=null
    private var search:NsdManager.DiscoveryListener?=null
    fun announce(port:Int) {
        val listener=object:NsdManager.RegistrationListener {
            override fun onRegistrationFailed(info:NsdServiceInfo,code:Int) {}
            override fun onUnregistrationFailed(info:NsdServiceInfo,code:Int) {}
            override fun onServiceRegistered(info:NsdServiceInfo) {}
            override fun onServiceUnregistered(info:NsdServiceInfo) {}
        }
        registration=listener
        manager.registerService(NsdServiceInfo().apply { serviceName="Pocket Studio"; serviceType=SERVICE; setPort(port) },
            NsdManager.PROTOCOL_DNS_SD,listener)
    }
    fun discover(found:(String)->Unit) {
        val listener=object:NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(type:String) {}
            override fun onDiscoveryStopped(type:String) {}
            override fun onStartDiscoveryFailed(type:String,code:Int) {}
            override fun onStopDiscoveryFailed(type:String,code:Int) {}
            override fun onServiceLost(info:NsdServiceInfo) {}
            override fun onServiceFound(info:NsdServiceInfo) {
                manager.resolveService(info,object:NsdManager.ResolveListener {
                    override fun onResolveFailed(service:NsdServiceInfo,code:Int) {}
                    override fun onServiceResolved(service:NsdServiceInfo) {
                        val host=service.host ?: return
                        if(host is Inet4Address && host.isSiteLocalAddress) found("PS1/${host.hostAddress}/${service.port}/")
                    }
                })
            }
        }
        search=listener
        manager.discoverServices(SERVICE,NsdManager.PROTOCOL_DNS_SD,listener)
    }
    override fun close() {
        registration?.let { runCatching { manager.unregisterService(it) } }
        search?.let { runCatching { manager.stopServiceDiscovery(it) } }
    }
}
