package com.afterglow.core

import org.jsoup.select.Evaluator
import org.jsoup.select.QueryParser

/** CSS selectors parsed once. They run for every message, and parsing them each time is slow on phones. */
internal object Q {
    val aHref: Evaluator = QueryParser.parse("a[href]")
    val media: Evaluator = QueryParser.parse("img, video, audio, source")
    val mediaSrc: Evaluator = QueryParser.parse("img[src], video[src], audio[src], source[src], a[href]")
    val ulLi: Evaluator = QueryParser.parse("ul, li")
    val li: Evaluator = QueryParser.parse("li")
    val div: Evaluator = QueryParser.parse("div")
    val a6p: Evaluator = QueryParser.parse("div._a6-p")
    val tr: Evaluator = QueryParser.parse("tr")
    val h2: Evaluator = QueryParser.parse("h2")
}
