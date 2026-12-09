package com.yohandeku32.nusamusic.data

import com.yohandeku32.nusamusic.model.Song
import org.junit.Assert.assertEquals
import org.junit.Test

class AppleSongwriterLoaderTest {
    @Test fun matchPrefersLocalAlbumAndRejectsOtherRecordingsAndArtists() {
        val song = Song(1L, "Sisa Rasa", "Mahalini", "fábula", "content://music/1", 254_863L, 1L)
        val search = """{"results":[
            {"kind":"song","trackName":"Sisa Rasa","artistName":"Another Artist","trackId":1,"trackTimeMillis":254863},
            {"kind":"song","trackName":"Sisa Rasa","artistName":"Mahalini","trackId":2,"trackTimeMillis":220000},
            {"kind":"song","trackName":"Sisa Rasa (Live)","artistName":"Mahalini","trackId":3,"trackTimeMillis":254863},
            {"kind":"song","trackName":"Sisa Rasa","artistName":"Mahalini","trackId":4,"trackTimeMillis":254863,"collectionName":"Single"},
            {"kind":"song","trackName":"Sisa Rasa","artistName":"Mahalini","trackId":5,"trackTimeMillis":254863,"collectionName":"fábula"}
        ]}"""
        assertEquals(listOf("5", "4"), matchedAppleSongIds(search, song))
    }

    @Test fun extractsWritersAndPublishersFromTheMatchingAppleSong() {
        val html = """<script id="serialized-server-data" type="application/json">
            {"data":[{"data":{"sections":[
                {"itemKind":"songDetailHeader","items":[{"contentDescriptor":{"identifiers":{"storeAdamID":"123"}}}]},
                {"itemKind":"songDetailItemLockup","items":[
                    {"name":"Vocal performer","roleNames":["Vocals"]},
                    {"name":"First writer","roleNames":["Songwriter"]},
                    {"name":"First writer","roleNames":["Composer"]},
                    {"name":"Second writer","roleNames":["Composer"]},
                    {"name":"Album producer","roleNames":["Producer"]},
                    {"name":"Record company","roleNames":["Record Label"]},
                    {"name":"Music company","roleNames":["Music Publisher"]}
                ]}
            ]}}]}
        </script>"""
        val credits = appleSongCreditsFromPage(html, "123")
        assertEquals(listOf("First writer", "Second writer"), credits.songwriters)
        assertEquals(listOf("Music company"), credits.publishers)
        assertEquals(SongCredits(), appleSongCreditsFromPage(html, "456"))
    }
}
