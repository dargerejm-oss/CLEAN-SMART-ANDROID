package com.jmdargere.cleansmart.data

import java.io.OutputStream
import java.util.concurrent.atomic.AtomicLong

/**
 * 2.3.12 : compteur d'activite montre dans le petit tableau du sablier. Il compte les octets reellement lus ou copies
 * depuis le debut du travail en cours : tant qu'il monte, on SAIT que ca travaille (meme sur un tres gros mail).
 */
object Activite {
    private val total = AtomicLong(0)
    fun remettre() = total.set(0)
    fun ajouter(n: Long) { if (n > 0) total.addAndGet(n) }
    fun octets(): Long = total.get()
}

/** Flux de sortie qui compte les octets qui passent (pour [Activite]). */
class SortieCompteuse(private val o: OutputStream) : OutputStream() {
    override fun write(b: Int) { o.write(b); Activite.ajouter(1) }
    override fun write(b: ByteArray, off: Int, len: Int) { o.write(b, off, len); Activite.ajouter(len.toLong()) }
    override fun flush() = o.flush()
    override fun close() = o.close()
}
