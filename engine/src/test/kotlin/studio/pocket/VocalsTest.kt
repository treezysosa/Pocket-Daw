package studio.pocket

import kotlin.test.*

class VocalsTest {
    @Test fun destinationIsAdditive() {
        val song=Project().arrangement
        val row=song.tracks.size
        assertSame(song,song.recordDestination(0))
        val next=song.recordDestination(row)
        assertEquals(song.tracks,next.tracks.dropLast(1))
        assertEquals("Vocal ${row+1}",next.tracks.last().name)
        assertFailsWith<IllegalArgumentException> { song.recordDestination(row+1) }
        assertFailsWith<IllegalArgumentException> { song.copy(tracks=List(64){Track("T$it",0)}).recordDestination(64) }
    }

    @Test fun preservesExistingInsertsAndClips() {
        val song=SongLayout(listOf(Track("Voice",0,listOf(Clip(0,16)))))
        var result=song
        for (preset in VocalPreset.entries) {
            val previous=result.strip(0).effects.inserts
            result=result.addVocalPreset(0,preset)
            assertEquals(previous+preset.chain,result.strip(0).effects.inserts)
            assertEquals(song.tracks.first().clips,result.tracks.first().clips)
        }
        assertFailsWith<IllegalArgumentException> { result.addVocalPreset(0,VocalPreset.CLEAR) }
    }
}
