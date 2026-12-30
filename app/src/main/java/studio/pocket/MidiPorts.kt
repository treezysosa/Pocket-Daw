package studio.pocket

import android.content.Context
import android.media.midi.*
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.*
import java.util.concurrent.Executors

@Suppress("DEPRECATION")
class MidiPorts(context:Context,private val session:Performance?=null):MidiManager.DeviceCallback() {
    private val manager=context.getSystemService(MidiManager::class.java)
    private val main=Handler(Looper.getMainLooper())
    private val writer=Executors.newSingleThreadExecutor()
    private var generation=0
    private var current:MidiDevice?=null
    private var input:MidiOutputPort?=null
    private var output:MidiInputPort?=null
    var devices by mutableStateOf(emptyList<MidiDeviceInfo>())
    var label by mutableStateOf("MIDI off")
    var transmit:(Int,Int,Int)->Unit={_,_,_->}
        private set
    fun start() {
        manager?.registerDeviceCallback(this,main)
        refresh()
    }
    private fun refresh() {
        devices=manager?.devices?.filter { it.outputPortCount+it.inputPortCount>0 }.orEmpty()
    }
    override fun onDeviceAdded(device:MidiDeviceInfo)=refresh()
    override fun onDeviceRemoved(device:MidiDeviceInfo) {
        if(current?.info?.id==device.id) close()
        refresh()
    }
    fun close() {
        generation++
        session?.panic()
        transmit={_,_,_->}
        session?.send=transmit
        val old=listOf(input,output,current)
        input=null; output=null; current=null
        writer.execute { old.forEach { runCatching { it?.close() } } }
        label="MIDI off"
    }
    fun dispose() {
        manager?.unregisterDeviceCallback(this)
        close()
        writer.shutdown()
    }
    fun connect(info:MidiDeviceInfo,port:MidiDeviceInfo.PortInfo) {
        close()
        val ticket=generation
        label="Connecting…"
        manager?.openDevice(info,{ device ->
            if(ticket!=generation) { device?.close(); return@openDevice }
            current=device
            val incoming=port.type==MidiDeviceInfo.PortInfo.TYPE_OUTPUT
            if(incoming) {
                val decoder=MidiStream { s,a,b -> session?.midi(s,a,b) }
                input=device?.openOutputPort(port.portNumber)
                input?.connect(object:MidiReceiver() {
                    override fun onSend(bytes:ByteArray,offset:Int,count:Int,timestamp:Long) {
                        val copy=bytes.copyOfRange(offset,offset+count)
                        main.post { if(ticket==generation) decoder.feed(copy) }
                    }
                })
            } else {
                output=device?.openInputPort(port.portNumber)
                output?.let { sink ->
                    transmit={s,a,b ->
                        writer.execute {
                            try { sink.send(byteArrayOf(s.toByte(),a.toByte(),b.toByte()),0,3) }
                            catch(_:java.io.IOException) { main.post { if(ticket==generation) close() } }
                        }
                    }
                }
            }
            session?.send=transmit
            if(input==null && output==null) { close(); label="Port unavailable" }
            else label=portTitle(info,port)
        },main)
    }
}

fun portTitle(info:MidiDeviceInfo,p:MidiDeviceInfo.PortInfo):String {
    val direction=if(p.type==MidiDeviceInfo.PortInfo.TYPE_OUTPUT) "From" else "To"
    return "$direction ${info.properties.getString(MidiDeviceInfo.PROPERTY_NAME) ?: info.id} · ${p.portNumber+1}"
}
