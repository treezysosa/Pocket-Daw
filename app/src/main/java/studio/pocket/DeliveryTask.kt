package studio.pocket

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.*
import java.io.*

class DeliveryTask {
    private val link=LocalLink()
    @Volatile private var cancelled=false
    var label by mutableStateOf("Preparing file")
    var percent by mutableIntStateOf(0)
    var invitation by mutableStateOf<Invitation?>(null)
    fun cancel() {
        cancelled=true
        kotlin.concurrent.thread { link.close() }
    }
    private fun update(f:Double) {
        if(cancelled) throw IOException("Cancelled")
        percent=(100*f).toInt().coerceIn(0,100)
    }

    fun run(context:Context,store:ProjectStore,p:Project,kind:Delivery,opt:MixOptions,
            output:Uri?,existing:Uri?,invite:Invitation?) {
        val resolver=context.contentResolver
        val discovery=Discovery(context)
        val tmp=File.createTempFile("delivery-", ".tmp",context.cacheDir)
        try {
            update(0.0)
            when {
                invite!=null -> {
                    label="Receiving"
                    link.receive(invite,tmp,::update)
                }
                existing!=null -> requireNotNull(resolver.openInputStream(existing)).use { input ->
                    tmp.outputStream().use { out ->
                        val buf=ByteArray(65536)
                        while(true) {
                            update(0.0)
                            val n=input.read(buf)
                            if(n<0) break
                            require(out.channel.position()+n<=2147483648L) { "Transfer exceeds 2 GiB" }
                            out.write(buf,0,n)
                        }
                    }
                }
                else -> store.deliver(p,kind,opt,tmp,::update)
            }
            update(0.0)
            if(output==null) {
                link.send(tmp,localAddress(),{
                    label="Waiting for receiver"
                    invitation=it
                    runCatching { discovery.announce(it.port) }
                }) {
                    invitation=null
                    label="Sending"
                    update(it)
                }
            } else {
                label="Saving"
                requireNotNull(resolver.openOutputStream(output,"wt")).use { out ->
                    tmp.inputStream().use { input ->
                        val buf=ByteArray(65536)
                        while(true) {
                            val n=input.read(buf)
                            if(n<0) break
                            out.write(buf,0,n)
                            update(input.channel.position().toDouble()/tmp.length())
                        }
                    }
                }
            }
        } catch(e:Exception) {
            if(cancelled) throw IOException("Cancelled",e)
            throw e
        } finally {
            tmp.delete()
            link.close()
            discovery.close()
        }
    }
}
