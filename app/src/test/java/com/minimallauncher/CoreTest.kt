package com.minimallauncher

import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreTest {
    private fun at(s: String) = LocalDateTime.parse(s)

    @Test fun nightsCrossMidnight() {
        assertEquals(at("2027-01-02T07:00"), Rule.nights.activeUntil(at("2027-01-01T22:00")))
        assertEquals(at("2027-01-02T07:00"), Rule.nights.activeUntil(at("2027-01-02T06:59")))
        assertNull(Rule.nights.activeUntil(at("2027-01-02T07:00")))
        assertNull(Rule.nights.activeUntil(at("2027-01-01T21:59")))
    }

    @Test fun workHoursSkipWeekend() {
        assertNotNull(Rule.work.activeUntil(at("2027-01-01T09:00"))) // Friday
        assertNull(Rule.work.activeUntil(at("2027-01-01T17:00")))
        assertNull(Rule.work.activeUntil(at("2027-01-02T10:00"))) // Saturday
    }

    @Test fun customNightBelongsToTheDayItStarts() {
        val friday = Rule.custom(20 * 60, 6 * 60, setOf(5))
        assertNotNull(friday.activeUntil(at("2027-01-02T05:00")))
        assertNull(friday.activeUntil(at("2027-01-01T05:00")))
        assertNull(friday.activeUntil(at("2027-01-02T20:30")))
    }

    @Test fun sameStartAndEndIsAFullDay() {
        val r = Rule.custom(480, 480, setOf(5))
        assertNotNull(r.activeUntil(at("2027-01-02T07:59")))
        assertNull(r.activeUntil(at("2027-01-02T08:00")))
    }

    @Test fun alwaysIsAlways() = assertNotNull(Rule.always.activeUntil(at("2027-01-01T12:00"))).let { }

    @Test fun readsRss() {
        val xml = """<?xml version="1.0"?><rss version="2.0"><channel><title>Site</title><link>https://a.id</link>
            <item><title><![CDATA[Harga &amp; Pasar]]></title><link>https://a.id/1?x=1&amp;y=2</link><pubDate>Fri, 01 Jan 2027 03:15:34 +0000</pubDate></item>
            <item><title>It&amp;#8217;s two</title><guid>https://a.id/2</guid></item><item><title></title></item></channel></rss>"""
        val h = Feed.parse(xml, "A")
        assertTrue(Feed.isFeed(xml))
        assertEquals(listOf("Harga & Pasar", "It\u2019s two"), h.map { it.title })
        assertEquals(listOf("https://a.id/1?x=1&y=2", "https://a.id/2"), h.map { it.link })
        assertEquals(1798773334L, h[0].time)
    }

    @Test fun readsAtom() {
        val xml = """<feed xmlns="http://www.w3.org/2005/Atom"><entry><id>x</id><published>2027-01-01T03:15:34Z</published>
            <link rel="self" href="https://a.id/self"/><link rel="alternate" type="text/html" href="https://a.id/post"/>
            <title type="html">Judul</title><content>&lt;p&gt;x&lt;/p&gt;</content></entry></feed>"""
        val h = Feed.parse(xml, "A").single()
        assertEquals("https://a.id/post", h.link)
        assertEquals("Judul", h.title)
        assertEquals(1798773334L, h.time)
    }

    @Test fun findsTheFeedInAPage() {
        val html = """<html><link rel="stylesheet" href="/a.css"><link rel="alternate" title="Comments Feed" type="application/rss+xml" href="/c">
            <link rel='alternate' type='application/rss+xml' href='/feed/'></html>"""
        assertFalse(Feed.isFeed(html))
        assertEquals("https://a.id/feed/", Feed.discover(html, "https://a.id/x"))
    }

    @Test fun readsReleaseTags() {
        assertEquals(12L, Updates.build("v1.0.12"))
        assertNull(Updates.build("v2.0-beta"))
        assertTrue(Updates.download("v1.0.12").endsWith("/v1.0.12/minimal-launcher.apk"))
    }

    @Test fun tidiesAddresses() {
        assertEquals("https://mojok.co", Feed.tidyAddress(" mojok.co "))
        assertEquals("https://a.id/x", Feed.tidyAddress("http://a.id/x"))
        assertNull(Feed.tidyAddress("hello"))
        assertNull(Feed.tidyAddress("file:///etc/passwd"))
        assertTrue("mojok.co" in Feed.googleNews("https://www.mojok.co/x"))
    }
}
