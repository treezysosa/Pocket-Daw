package studio.pocket

import android.media.MediaExtractor
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.net.InetAddress
import java.nio.file.Files
import java.util.concurrent.*
import java.util.zip.ZipFile
import org.junit.Test

class DeliveryDeviceTest {
    private val root=Files.createTempDirectory(InstrumentationRegistry.getInstrumentation()
        .targetContext.cacheDir.toPath(),"delivery").toFile()

    @Test fun renderAndRead() {
        try {
            val store=ProjectStore(root)
            val clip=Clip(0,8,notes=listOf(Note(0,1920,69,127)))
            val p=Project(bpm=120,arrangement=SongLayout(listOf(Track("Keys",0,listOf(clip)))))
            val opt=MixOptions(bits=16,tail=0)
            val cancelled=runCatching {
                store.deliver(p,Delivery.WAV,opt,File(root,"interrupt.wav")) {
                    if(it>0.1) throw java.io.IOException("cancel")
                }
            }
            check(cancelled.exceptionOrNull()?.message=="cancel")
            for(kind in Delivery.values().filter { it.supported(opt.rate) }) {
                val file=File(root,"out."+kind.ext)
                store.deliver(p,kind,opt,file) {}
                check(file.length()>32) { kind.title }
                when(kind) {
                    Delivery.DESKTOP -> ZipFile(file).use {
                        check(it.getEntry("Master.wav").size==192044L)
                        check(it.getEntry("Stems/1.wav").size==192044L)
                        check(it.getEntry("MIDI/1.mid").size>20)
                    }
                    Delivery.PROJECT,Delivery.MIDI -> Unit
                    else -> {
                        val reader=MediaExtractor()
                        try {
                            reader.setDataSource(file.absolutePath)
                            check(reader.trackCount==1)
                            reader.selectTrack(0)
                            check(reader.sampleSize>0) { kind.title }
                        } finally { reader.release() }
                    }
                }
            }
        } finally { root.deleteRecursively() }
    }

    @Test fun pairedTransfer() = transfer(false)
    @Test fun rejectWrongToken() = transfer(true)
    @Test fun rejectWrongSender() = transfer(false,wrongSender=true)

    private fun transfer(reject:Boolean,wrongSender:Boolean=false) {
        val executor=Executors.newSingleThreadExecutor()
        val server=LocalLink()
        try {
            val src=File(root,"source")
            src.writeBytes(ByteArray(150000){it.toByte()})
            val dst=File(root,"dest")
            val ready=CompletableFuture<Invitation>()
            val sent=executor.submit {
                try { server.send(src,InetAddress.getByName("127.0.0.1"),{ready.complete(it)},{}) }
                catch(e:Throwable) { ready.completeExceptionally(e); throw e }
            }
            val code=ready.get(20,TimeUnit.SECONDS).code
            if(wrongSender) {
                val invite=Invitation.parse(code)
                val changed=(if(invite.key.first()=='A') "B" else "A")+invite.key.drop(1)
                val failure=runCatching { LocalLink().use { it.receive(invite.copy(key=changed),dst) {} } }
                check(failure.exceptionOrNull() is javax.net.ssl.SSLException && !dst.exists())
                return
            }
            if(reject) {
                val invalid=code.dropLast(1)+(if(code.last()=='A') "B" else "A")
                val error=runCatching { LocalLink().use { it.receive(Invitation.parse(invalid),dst) {} } }
                check(error.isFailure && !dst.exists())
                val reason=runCatching { sent.get(10,TimeUnit.SECONDS) }.exceptionOrNull()
                check(reason?.cause?.message=="Unauthorized receiver")
                return
            }
            try { LocalLink().use { it.receive(Invitation.parse(code),dst) {} } }
            catch(e:Exception) {
                val cause=runCatching { sent.get(5,TimeUnit.SECONDS) }.exceptionOrNull()
                throw AssertionError("Receiver $e, sender ${cause?.cause}, detail ${cause?.cause?.cause}",e)
            }
            sent.get(10,TimeUnit.SECONDS)
            check(dst.readBytes().contentEquals(src.readBytes()))
        } finally {
            server.close()
            executor.shutdownNow()
            root.deleteRecursively()
        }
    }
}
