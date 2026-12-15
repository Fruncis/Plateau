package com.plateau.app.domain.body

/** Il palmo conta come visto solo se c'è in almeno [needed] degli ultimi [window] fotogrammi: un falso positivo non basta. */
class PalmVote(private val window: Int = 5, private val needed: Int = 3) {
    private val frames = ArrayDeque<Boolean>()

    /** Aggiunge un fotogramma; true se ora il palmo è visto. */
    fun add(isPalm: Boolean): Boolean {
        frames.addLast(isPalm)
        if (frames.size > window) frames.removeFirst()
        return frames.count { it } >= needed
    }

    fun reset() = frames.clear()
}
