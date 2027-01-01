package com.imageguard.app

/** Decides what to do with each website lookup. Pure Kotlin, unit-tested. */
class FilterRules(private val blocked: Set<String>) {

    sealed class Decision {
        object Block : Decision()
        /** Answer with the address of the search engine's forced-SafeSearch host. */
        data class SafeSearch(val host: String) : Decision()
        object Forward : Decision()
        /** Look up through a normal (non-family) DNS server, e.g. so YouTube isn't restricted. */
        object ForwardUnfiltered : Decision()
    }

    fun decide(
        rawName: String,
        blockSteamCommunity: Boolean = false,
        blockReddit: Boolean = false,
        blockTwitter: Boolean = false,
        blockLive2d: Boolean = false,
        blockAdultGames: Boolean = false,
    ): Decision {
        val name = rawName.lowercase().trimEnd('.')
        safeSearchHost(name)?.let { return Decision.SafeSearch(it) }
        if (isBlocked(name)) return Decision.Block
        if (blockSteamCommunity && matchesSuffix(name, STEAM_USER_CONTENT)) return Decision.Block
        if (blockReddit && matchesSuffix(name, REDDIT_DOMAINS)) return Decision.Block
        if (blockTwitter && matchesSuffix(name, TWITTER_DOMAINS)) return Decision.Block
        if (blockLive2d && isLive2dViewer(name)) return Decision.Block
        if (blockAdultGames && isAdultGameSite(name)) return Decision.Block
        if (name in YOUTUBE) return Decision.ForwardUnfiltered
        return Decision.Forward
    }

    /** Known Live2D / Spine model viewer sites, plus any host name that says it is one. */
    fun isLive2dViewer(name: String): Boolean =
        matchesSuffix(name, LIVE2D_VIEWERS) ||
            LIVE2D_KEYWORDS.any { k -> name.split('.').any { it.contains(k) } }

    /** Adult game wikis, stores and databases, plus any host name with an explicit word in it. */
    fun isAdultGameSite(name: String): Boolean =
        matchesSuffix(name, ADULT_GAME_SITES) ||
            ADULT_KEYWORDS.any { k -> name.split('.').any { it.contains(k) } }

    private fun matchesSuffix(name: String, set: Set<String>): Boolean =
        set.any { name == it || name.endsWith(".$it") }

    /** True if the name or any parent domain is on a blocklist. */
    fun isBlocked(name: String): Boolean {
        var n = name
        while (true) {
            if (n in ALWAYS_BLOCKED || n in OTHER_SEARCH_ENGINES || n in blocked) return true
            val dot = n.indexOf('.')
            if (dot < 0 || dot == n.length - 1) return false
            n = n.substring(dot + 1)
            if (!n.contains('.')) return false // don't match bare TLDs like "com"
        }
    }

    companion object {
        private val GOOGLE = Regex("^(www\\.)?google(\\.[a-z]{2,3}){1,2}$")
        private val BING = setOf("bing.com", "www.bing.com")
        private val DUCKDUCKGO = setOf("duckduckgo.com", "www.duckduckgo.com", "start.duckduckgo.com")
        /**
         * YouTube hosts that family DNS services rewrite to force Restricted Mode. They are looked
         * up through an unfiltered server so YouTube (app and website) works normally.
         */
        private val YOUTUBE = setOf(
            "www.youtube.com", "m.youtube.com", "youtube.com",
            "youtubei.googleapis.com", "youtube.googleapis.com", "www.youtube-nocookie.com",
        )

        /**
         * Servers for user-uploaded Steam content: Community Hub artwork, screenshots, Workshop
         * and guide images, and images shared in chat. The store, login, Steam Guard and chat
         * itself use other servers and keep working.
         */
        val STEAM_USER_CONTENT = setOf(
            "steamusercontent.com", // images.steamusercontent.com and other UGC hosts
            "steamuserimages-a.akamaihd.net",
            "steamusercontent-a.akamaihd.net",
        )

        /** reddit.com plus the servers for its images, videos and app API. */
        val REDDIT_DOMAINS = setOf(
            "reddit.com", "redd.it", "redditmedia.com", "redditstatic.com",
            "reddituploads.com", "reddit.app.link", "redditspace.com",
        )

        /** X / Twitter, its image and video servers (twimg.com) and its link shortener. */
        val TWITTER_DOMAINS = setOf("x.com", "twitter.com", "twimg.com", "t.co", "tweetdeck.com")

        /**
         * Live2D viewer sites. Viewers on GitHub Pages can only be blocked per account
         * (DNS can't see the path), so whole *.github.io accounts that host viewers are listed.
         */
        val LIVE2D_VIEWERS = setOf(
            "l2d.su", "azurlane.nagami.moe", "nikke-db.pages.dev", "nikke-db-legacy.pages.dev",
            "imduck42.github.io", "zuttodos.github.io", "guansss.github.io", "chaoray.github.io",
            "alg-wiki.github.io", "kka-aris.github.io", "respectz.github.io",
            "bungaku-moe.github.io", "live2dviewerex.com", "pavostudio.com",
        )
        val LIVE2D_KEYWORDS = listOf("live2dviewer", "live2d-viewer", "l2dviewer", "l2d-viewer", "spineviewer", "spine-viewer")

        /**
         * Wikis, stores and databases for pornographic games. Fandom and Miraheze give every wiki
         * its own name, so single wikis can be blocked without blocking the whole site.
         */
        val ADULT_GAME_SITES = setOf(
            // Wikis
            "ntk.fandom.com", "marchen-nocturne.fandom.com", "crush-crush.fandom.com",
            "kamihime-project.fandom.com", "kamihimeproject.fandom.com", "koihime.fandom.com",
            "monstergirlencyclopedia.fandom.com", "monster-girl-quest.fandom.com",
            "mgq.miraheze.org", "monstergirlencyclopedia.miraheze.org",
            "kamihimeproject.net",
            // Adult game stores, forums and databases
            "nutaku.net", "nutaku.com", "f95zone.to", "f95zone.com", "dlsite.com", "johren.net",
            "dmm.co.jp", "fanza.com", "erogamescape.dyndns.org", "erogamescape.org", "vndb.org",
            "lewdzone.com", "hentaigamer.org",
            // Image boards full of explicit game art
            "donmai.us", "gelbooru.com", "rule34.xxx", "rule34.paheal.net", "e621.net",
            "sankakucomplex.com", "yande.re", "konachan.com",
        )
        val ADULT_KEYWORDS = listOf("hentai", "nsfw", "r18", "eroge", "ecchi", "rule34", "porn", "lewd")

        const val GOOGLE_SAFE = "forcesafesearch.google.com"
        const val BING_SAFE = "strict.bing.com"
        const val DUCKDUCKGO_SAFE = "safe.duckduckgo.com"

        /**
         * Blocked regardless of the blocklist:
         *  - Firefox's canary domain, which makes Firefox turn off its own encrypted DNS;
         *  - well-known encrypted-DNS (DoH) servers that apps could use to get around the filter;
         *  - search engines that can't be forced into SafeSearch.
         */
        val ALWAYS_BLOCKED = setOf(
            "use-application-dns.net",
            "dns.google", "dns.google.com", "cloudflare-dns.com", "one.one.one.one",
            "dns.quad9.net", "dns9.quad9.net", "dns10.quad9.net", "dns11.quad9.net",
            "doh.opendns.com", "dns.nextdns.io", "doh.cleanbrowsing.org", "dns.adguard.com",
            "dns.adguard-dns.com", "doh.dns.sb", "dns.mullvad.net", "doh.mullvad.net",
            "dns.controld.com", "freedns.controld.com",
        )

        /**
         * Search engines whose SafeSearch can't be forced at the network level. Blocking them
         * (and their sub-domains) leaves Google, Bing and DuckDuckGo, which are locked to SafeSearch.
         */
        val OTHER_SEARCH_ENGINES = setOf(
            "search.brave.com", "yandex.com", "yandex.ru", "yandex.net", "ya.ru",
            "search.yahoo.com", "search.yahoo.co.jp", "startpage.com", "ecosia.org",
            "qwant.com", "mojeek.com", "presearch.com", "presearch.org", "search.aol.com",
            "ask.com", "kagi.com", "you.com", "metager.org", "metager.de", "dogpile.com",
            "webcrawler.com", "info.com", "yep.com", "search.seznam.cz", "search.naver.com",
            "www.baidu.com", "m.baidu.com", "image.baidu.com", "leta.mullvad.net",
            "search.marginalia.nu", "search.lycos.com", "gibiru.com", "searx.be",
            "html.duckduckgo.com", "lite.duckduckgo.com",
        )

        fun safeSearchHost(name: String): String? = when {
            GOOGLE.matches(name) -> GOOGLE_SAFE
            name in BING -> BING_SAFE
            name in DUCKDUCKGO -> DUCKDUCKGO_SAFE
            else -> null
        }

        /** Parses a hosts file or plain domain list into a set of domains. */
        fun parseList(lines: Sequence<String>): HashSet<String> {
            val out = HashSet<String>(200_000)
            for (raw in lines) {
                val line = raw.substringBefore('#').trim()
                if (line.isEmpty()) continue
                val parts = line.split(' ', '\t').filter { it.isNotEmpty() }
                val domain = (if (parts.size >= 2) parts[1] else parts[0]).lowercase()
                if (domain.contains('.') && domain != "localhost" && !domain.endsWith(".localdomain")) {
                    out += domain
                }
            }
            return out
        }
    }
}
