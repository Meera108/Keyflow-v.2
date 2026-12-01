package com.example.domain

import java.util.concurrent.ConcurrentHashMap

enum class SuggestionCaseMode {
    LOWERCASE,
    TITLE_CASE,
    ALL_CAPS
}

object WordSuggestionEngine {

    private val learnedWords = ConcurrentHashMap<String, Int>()

    // High-frequency everyday English + Hinglish chat words ordered roughly by usefulness
    private val baseVocabulary: List<String> = listOf(
        // Pronouns, auxiliaries, common short words
        "the", "that", "this", "there", "their", "they", "them", "then", "than", "these", "those",
        "what", "when", "where", "which", "who", "whom", "whose", "why", "while", "with", "without",
        "have", "has", "had", "having", "will", "would", "could", "should", "shall", "might", "must",
        "can", "cannot", "cant", "couldnt", "shouldnt", "wouldnt", "does", "did", "done", "doing",
        "are", "were", "was", "been", "being", "am", "is", "it", "its", "you", "your", "yours",
        "yourself", "we", "our", "ours", "us", "my", "mine", "myself", "me", "he", "him", "his",
        "she", "her", "hers", "and", "but", "for", "not", "now", "new", "from", "into", "onto",
        "about", "above", "across", "after", "again", "against", "almost", "alone", "along",
        "already", "also", "always", "among", "another", "any", "anybody", "anyone", "anything",
        "anyway", "anywhere", "around", "ask", "asked", "asking", "away",
        // Greetings & chat essentials
        "hello", "hey", "hi", "hii", "morning", "afternoon", "evening", "night", "good", "great",
        "nice", "fine", "well", "best", "better", "cool", "awesome", "amazing", "perfect", "super",
        "welcome", "please", "thank", "thanks", "thankyou", "sorry", "excuse", "okay", "ok",
        "yes", "yeah", "yep", "no", "nope", "never", "maybe", "probably", "definitely", "sure",
        "really", "actually", "literally", "seriously", "honestly", "totally", "completely",
        // Daily verbs & actions
        "come", "coming", "came", "go", "going", "gone", "went", "get", "getting", "got",
        "give", "giving", "gave", "given", "take", "taking", "took", "taken", "make", "making",
        "made", "know", "knowing", "knew", "known", "think", "thinking", "thought", "see", "seeing",
        "saw", "seen", "look", "looking", "looked", "want", "wanted", "need", "needed", "like",
        "liked", "love", "loved", "miss", "missed", "missing", "wait", "waiting", "waited",
        "send", "sending", "sent", "reply", "replied", "message", "messages", "chat", "call",
        "calling", "called", "text", "texting", "type", "typing", "typed", "talk", "talking",
        "speak", "speaking", "tell", "telling", "told", "say", "saying", "said", "hear", "heard",
        "listen", "listening", "watch", "watching", "read", "reading", "write", "writing", "wrote",
        "work", "working", "worked", "play", "playing", "played", "start", "starting", "started",
        "stop", "stopped", "try", "trying", "tried", "help", "helping", "helped", "check",
        "checking", "checked", "confirm", "confirmed", "update", "updated", "share", "shared",
        "open", "opened", "close", "closed", "save", "saved", "delete", "deleted", "find",
        "found", "keep", "kept", "leave", "left", "reach", "reached", "reaching", "meet",
        "meeting", "stay", "staying", "sleep", "sleeping", "wake", "waking", "eat", "eating",
        "drink", "drinking", "drive", "driving", "walk", "walking", "run", "running", "buy",
        "buying", "bought", "pay", "paying", "paid", "learn", "learning", "study", "studying",
        "remember", "forget", "forgot", "understand", "believe", "hope", "hoping", "wish",
        "feel", "feeling", "felt", "seem", "seems", "become", "became", "bring", "brought",
        "carry", "change", "changed", "choose", "chose", "clean", "clear", "complete", "completed",
        "continue", "control", "copy", "count", "create", "created", "decide", "decided",
        "deliver", "delivered", "design", "develop", "enjoy", "enjoyed", "enter", "explain",
        "finish", "finished", "follow", "followed", "happen", "happened", "hold", "holding",
        "include", "join", "joined", "laugh", "laughing", "live", "living", "move", "moving",
        "order", "ordered", "plan", "planning", "post", "posted", "prepare", "promise",
        "protect", "provide", "pull", "push", "put", "putting", "receive", "received",
        "record", "recorded", "recording", "relax", "remain", "remove", "repeat", "report",
        "request", "require", "return", "review", "search", "select", "selected", "serve",
        "set", "setting", "settings", "show", "showing", "shown", "sign", "sit", "sitting",
        "smile", "smiling", "solve", "sound", "sounds", "spend", "stand", "standing", "support",
        "thankful", "touch", "travel", "trust", "turn", "use", "using", "used", "visit",
        "wear", "wearing", "win", "winning", "won", "wonder", "worry",
        // Time & days
        "today", "tomorrow", "tonight", "yesterday", "minute", "minutes", "hour", "hours",
        "day", "days", "week", "weeks", "month", "months", "year", "years", "time", "times",
        "morning", "noon", "night", "weekend", "monday", "tuesday", "wednesday", "thursday",
        "friday", "saturday", "sunday", "january", "february", "march", "april", "may", "june",
        "july", "august", "september", "october", "november", "december", "early", "late", "later",
        "soon", "quick", "quickly", "fast", "slow", "shortly", "moment", "second", "seconds",
        // Nouns, places, tech, people
        "friend", "friends", "family", "brother", "sister", "mother", "father", "mom", "dad",
        "home", "house", "room", "office", "school", "college", "class", "city", "country",
        "world", "place", "street", "road", "car", "bike", "bus", "train", "flight", "ticket",
        "food", "water", "coffee", "tea", "lunch", "dinner", "breakfast", "money", "price",
        "phone", "mobile", "laptop", "computer", "screen", "keyboard", "camera", "photo",
        "picture", "video", "audio", "music", "song", "game", "app", "apps", "link", "file",
        "folder", "email", "address", "number", "password", "account", "profile", "status",
        "story", "group", "person", "people", "everyone", "everybody", "everything", "someone",
        "somebody", "something", "nobody", "nothing", "name", "word", "words", "line", "text",
        "paper", "book", "page", "note", "notes", "list", "plan", "idea", "question", "answer",
        "problem", "issue", "solution", "reason", "result", "detail", "details", "info",
        "information", "weather", "rain", "sunny", "cold", "hot", "warm", "animal", "animals",
        "cow", "dog", "cat", "bird", "tree", "flower", "nature", "health", "doctor", "medicine",
        "happy", "sad", "angry", "tired", "busy", "free", "ready", "easy", "hard", "difficult",
        "important", "special", "different", "same", "similar", "true", "false", "right", "wrong",
        "real", "fake", "safe", "secure", "strong", "weak", "light", "dark", "bright", "heavy",
        "high", "low", "long", "short", "big", "small", "large", "little", "old", "young",
        "beautiful", "cute", "pretty", "smart", "funny", "kind", "sweet", "crazy", "awesome",
        "wonderful", "fantastic", "excellent", "brilliant", "terrible", "horrible", "boring",
        "interesting", "exciting", "helpful", "useful", "possible", "impossible", "available",
        // Common Hinglish / conversational words
        "kya", "kaise", "kaisa", "kaisi", "kahan", "kidhar", "kyu", "kyun", "kyunki", "kab",
        "kaun", "koi", "kuch", "karo", "karna", "karta", "karti", "karte", "kiya", "kiye",
        "acha", "accha", "ache", "theek", "thik", "haan", "han", "nahi", "nhi", "na", "mat",
        "bhai", "yaar", "dost", "bro", "broski", "ghar", "kaam", "batao", "bata", "bolo",
        "bol", "suno", "sun", "dekho", "dekh", "chalo", "chal", "aao", "aa", "jao", "jaa",
        "ruko", "ruk", "abhi", "kal", "aaj", "parso", "subah", "shaam", "raat", "dopahar",
        "bahut", "bohot", "thoda", "thodi", "zyada", "jyada", "jaldi", "aaram", "bilkul",
        "zaroor", "jarur", "shayad", "samajh", "samjha", "pata", "bhej", "bhejo", "bheja",
        "milte", "milan", "khana", "khaya", "pani", "paise", "naam", "baat", "baatein", "sab",
        "sabhi", "log", "mera", "meri", "mere", "tera", "teri", "tere", "tum", "tumhara",
        "tumhari", "aap", "aapka", "aapki", "hum", "humara", "humari", "woh", "wo", "yeh", "ye",
        "iska", "iski", "uska", "uski", "chota", "choti", "bada", "badi", "naya", "nayi",
        "purana", "purani", "mast", "badhiya", "badiya", "ekdum", "bas", "sirf", "phir", "fir",
        "lekin", "magar", "agar", "toh", "tab", "jab", "yahan", "wahan", "idhar", "udhar",
        "paas", "door", "upar", "neeche", "andar", "bahar", "pehle", "baad", "sath", "saath",
        "khabar", "haal", "chalega", "chlega", "hoga", "hogi", "honge", "raha", "rahi", "rahe",
        "wala", "wali", "wale", "dena", "lena", "de", "le", "do", "lo"
    ).distinct()

    fun learnFromText(text: String) {
        if (text.isBlank()) return
        val tokens = text.split(Regex("[^A-Za-z']+"))
        for (raw in tokens) {
            val clean = raw.trim('\'').lowercase()
            if (clean.length in 2..24 && clean.all { it.isLetter() || it == '\'' }) {
                learnedWords[clean] = (learnedWords[clean] ?: 0) + 1
            }
        }
    }

    fun suggest(
        rawPrefix: String,
        caseMode: SuggestionCaseMode,
        maxResults: Int = 3
    ): List<String> {
        val prefix = rawPrefix.trim()
        if (prefix.isEmpty() || !prefix.all { it.isLetter() || it == '\'' }) {
            return emptyList()
        }
        val lowerPrefix = prefix.lowercase()
        val seen = LinkedHashSet<String>()
        val results = ArrayList<String>(maxResults)

        // 1. Learned / recently used words matching prefix (highest priority)
        val learnedMatches = learnedWords.entries
            .asSequence()
            .filter { (word, _) -> word.startsWith(lowerPrefix) }
            .sortedWith(
                compareByDescending<Map.Entry<String, Int>> { it.value }
                    .thenBy { it.key.length }
            )
            .map { it.key }

        for (word in learnedMatches) {
            if (results.size >= maxResults) break
            // For 1-char typing, skip 1-char exact match so helpful completions appear
            if (lowerPrefix.length == 1 && word.length == 1) continue
            if (seen.add(word)) {
                results.add(formatWord(word, rawPrefix, caseMode))
            }
        }

        // 2. Curated base vocabulary matching prefix
        if (results.size < maxResults) {
            val vocabMatches = baseVocabulary
                .asSequence()
                .filter { it.startsWith(lowerPrefix) }
                .sortedWith(
                    compareBy<String> { word ->
                        when {
                            lowerPrefix.length >= 2 && word == lowerPrefix -> 0
                            word.length <= lowerPrefix.length + 4 -> 1
                            else -> 2
                        }
                    }
                )

            for (word in vocabMatches) {
                if (results.size >= maxResults) break
                if (lowerPrefix.length == 1 && word.length == 1 && word != "i" && word != "a") continue
                if (seen.add(word)) {
                    results.add(formatWord(word, rawPrefix, caseMode))
                }
            }
        }

        return results
    }

    private fun formatWord(
        lowerWord: String,
        rawPrefix: String,
        caseMode: SuggestionCaseMode
    ): String {
        val prefixStartedUpper = rawPrefix.firstOrNull()?.isUpperCase() == true
        val prefixAllUpper = rawPrefix.length >= 2 && rawPrefix.all { !it.isLetter() || it.isUpperCase() }
        return when {
            caseMode == SuggestionCaseMode.ALL_CAPS -> lowerWord.uppercase()
            caseMode == SuggestionCaseMode.TITLE_CASE -> lowerWord.replaceFirstChar { it.uppercaseChar() }
            prefixAllUpper -> lowerWord.uppercase()
            prefixStartedUpper -> lowerWord.replaceFirstChar { it.uppercaseChar() }
            else -> lowerWord
        }
    }
}
