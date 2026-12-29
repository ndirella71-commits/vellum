package com.vellum.reader.data.repository

import com.vellum.reader.domain.model.Summary

/**
 * Built-in summary library. All works summarised are in the public domain and every
 * summary below is original copy written for Vellum.
 */
object SummarySeed {
    private fun cover(isbn: String): String = "https://covers.openlibrary.org/b/isbn/$isbn-L.jpg"

    val summaries: List<Summary> = listOf(
        Summary(
            id = "meditations",
            title = "Meditations",
            author = "Marcus Aurelius",
            category = "Philosophy",
            headline = "You control your judgment, not the world.",
            body = "Marcus Aurelius wrote these notes for himself while commanding armies on the Danube frontier. " +
                "The private journal of a Roman emperor, they read less like doctrine and more like a man rehearsing " +
                "the same few truths until they hold under pressure.\n\n" +
                "The central move is a division of labour: events are outside your control, but your judgment about " +
                "them is yours. Pain is real, yet the story you tell about it is a second layer you can edit. " +
                "He returns again and again to impermanence — empires, reputations and bodies all pass — and asks " +
                "what remains worth doing today. The answer is character: act justly, speak plainly, accept what " +
                "arrives, and stop waiting for a better moment to begin.",
            quote = "You have power over your mind — not outside events. Realize this, and you will find strength.",
            readTimeMinutes = 6,
            coverUrl = cover("9780140449334"),
        ),
        Summary(
            id = "art-of-war",
            title = "The Art of War",
            author = "Sun Tzu",
            category = "Strategy",
            headline = "Win before the battle begins.",
            body = "Sun Tzu's thirteen chapters are usually quoted and rarely read as a whole. Read whole, they are " +
                "a manual for avoiding waste: the best victory is the one that costs nothing, and the worst plan is " +
                "the one that drags on.\n\n" +
                "The book treats information as the real battlefield. Know yourself and your opponent, choose ground " +
                "deliberately, and let position do the work that force would otherwise have to do. Deception is not " +
                "glamourised; it is simply the recognition that what an opponent believes shapes what they do. " +
                "The practical residue is a habit of asking, before any contest, whether the contest is necessary at all.",
            quote = "Supreme excellence consists of breaking the enemy's resistance without fighting.",
            readTimeMinutes = 5,
            coverUrl = cover("9781599869773"),
        ),
        Summary(
            id = "walden",
            title = "Walden",
            author = "Henry David Thoreau",
            category = "Nature",
            headline = "Simplify, then simplify again.",
            body = "Thoreau spent two years in a cabin by Walden Pond and turned the experiment into an argument about " +
                "how much of modern life is optional. His target is not comfort but the quiet accumulation of " +
                "possessions and obligations that consumes the time they were meant to protect.\n\n" +
                "The book is also a close observation of a place: ice, loons, woodcutters, the sound of a train. " +
                "Thoreau's claim is that attention is a form of wealth. Strip life to its essentials, he argues, and " +
                "you discover what you actually want. The famous line about marching to a different drummer is not " +
                "a slogan for eccentricity; it is a defence of deliberate choice.",
            quote = "I went to the woods because I wished to live deliberately, to front only the essential facts of life.",
            readTimeMinutes = 7,
            coverUrl = cover("9780486284958"),
        ),
        Summary(
            id = "the-republic",
            title = "The Republic",
            author = "Plato",
            category = "Philosophy",
            headline = "Justice is the health of the soul.",
            body = "Plato's dialogue begins with a simple question — what is justice? — and keeps widening until it " +
                "has built a city, an education system and a theory of knowledge. The famous cave allegory sits at " +
                "the centre: most of us mistake shadows on a wall for the world.\n\n" +
                "Socrates argues that injustice damages the person who commits it more than the person who suffers " +
                "it, because it disorders the soul the way disease disorders the body. The ideal city is less a " +
                "blueprint than a thought experiment about what a community would need if it were organised around " +
                "wisdom rather than appetite. Read critically, it is a provocation about who should rule and why.",
            quote = "The heaviest penalty for declining to rule is to be ruled by someone inferior to yourself.",
            readTimeMinutes = 8,
            coverUrl = cover("9780140455113"),
        ),
        Summary(
            id = "the-prince",
            title = "The Prince",
            author = "Niccolò Machiavelli",
            category = "Politics",
            headline = "Power is kept by those who see the world as it is.",
            body = "Machiavelli wrote The Prince after losing his post in Florence, and the book reads like a job " +
                "application from a man who had seen how quickly goodwill evaporates. He separates what rulers " +
                "ought to do from what they actually do, and refuses to pretend the gap does not exist.\n\n" +
                "The advice is colder than its reputation. A prince should be feared rather than loved when he " +
                "cannot be both, but must avoid being hated; he should rely on his own arms rather than mercenaries; " +
                "he should act decisively when fortune turns. The book's enduring value is diagnostic: it teaches " +
                "readers to notice when power is being exercised and what it costs to keep it.",
            quote = "Everyone sees what you appear to be, few experience what you really are.",
            readTimeMinutes = 6,
            coverUrl = cover("9780140447521"),
        ),
        Summary(
            id = "great-gatsby",
            title = "The Great Gatsby",
            author = "F. Scott Fitzgerald",
            category = "Fiction",
            headline = "The dream glitters until you hold it.",
            body = "Nick Carraway rents a small house on Long Island next to a mansion that throws parties nobody " +
                "understands. The owner, Jay Gatsby, has built a fortune and a persona around a single hope: that " +
                "the past can be repeated if enough money is spent on it.\n\n" +
                "Fitzgerald's prose is precise about surfaces — the green light, the valley of ashes, the shirts " +
                "spread across a bed — and those surfaces carry the whole tragedy. Gatsby's dream is not love so " +
                "much as the belief that wealth can make a person timeless. The novel's final image of boats beating " +
                "against the current is the book's verdict on every version of that belief.",
            quote = "So we beat on, boats against the current, borne back ceaselessly into the past.",
            readTimeMinutes = 5,
            coverUrl = cover("9780743273565"),
        ),
        Summary(
            id = "pride-and-prejudice",
            title = "Pride and Prejudice",
            author = "Jane Austen",
            category = "Fiction",
            headline = "First impressions are rarely the whole story.",
            body = "Elizabeth Bennet and Mr Darcy are both intelligent, both proud, and both wrong about each other " +
                "within the first fifty pages. Austen's comedy works because the reader can see the misreading " +
                "forming before the characters can.\n\n" +
                "The novel is a study in correction. Elizabeth's wit is real, but so is her tendency to trust a " +
                "clever first impression; Darcy's reserve is real, but so is his arrogance. Their slow reassessment " +
                "of each other is the plot. Around them, Austen sketches a world where marriage is an economic " +
                "decision, and makes the case that judgment — not income — is what makes a partnership survive.",
            quote = "It is a truth universally acknowledged, that a single man in possession of a good fortune, must be in want of a wife.",
            readTimeMinutes = 6,
            coverUrl = cover("9780141439518"),
        ),
        Summary(
            id = "moby-dick",
            title = "Moby-Dick",
            author = "Herman Melville",
            category = "Adventure",
            headline = "Obsession is a tide that never turns.",
            body = "Ishmael goes to sea because the land makes him restless, and signs onto the Pequod without asking " +
                "too many questions. The captain, Ahab, has one purpose: to hunt the white whale that took his leg. " +
                "Everything else — the crew, the cargo, the ship itself — becomes fuel for that purpose.\n\n" +
                "Melville packs the novel with encyclopaedic chapters about whales and whaling, which slow the story " +
                "and widen it at once. The white whale is never simply a whale; it is whatever a person cannot " +
                "accept. Ahab's monomania is terrifying because it is coherent: he has organised his whole life " +
                "around a wound, and the book shows what that costs everyone aboard.",
            quote = "Call me Ishmael.",
            readTimeMinutes = 7,
            coverUrl = cover("9780142437247"),
        ),
        Summary(
            id = "frankenstein",
            title = "Frankenstein",
            author = "Mary Shelley",
            category = "Gothic",
            headline = "Creation without care becomes catastrophe.",
            body = "Victor Frankenstein assembles a living being and then recoils from it. The creature is not born " +
                "evil; he is born unparented. Shelley's novel follows the consequences of that abandonment with " +
                "almost clinical patience.\n\n" +
                "The creature teaches himself language and reads Paradise Lost, and his account of loneliness is " +
                "the moral centre of the book. Victor's failure is not ambition alone but the refusal to take " +
                "responsibility for what ambition produced. Written when Shelley was a teenager, the novel remains " +
                "the sharpest story we have about technology that outruns the willingness to care for it.",
            quote = "Beware; for I am fearless, and therefore powerful.",
            readTimeMinutes = 5,
            coverUrl = cover("9780486282114"),
        ),
        Summary(
            id = "the-odyssey",
            title = "The Odyssey",
            author = "Homer",
            category = "Epic",
            headline = "The way home is the making of the hero.",
            body = "Odysseus spends ten years trying to get home after the Trojan War, and most of the obstacles are " +
                "not monsters but delays: hospitality, curiosity, hunger, pride. The poem is less a travelogue than " +
                "a study of what a person becomes while waiting to arrive.\n\n" +
                "The monsters are memorable because each one tests a different weakness. The Cyclops tests cunning, " +
                "the Sirens test curiosity, Calypso tests comfort. Meanwhile, at home, Penelope holds the household " +
                "together with her own kind of intelligence. Homer's insight is that the journey and the return are " +
                "one continuous act of character.",
            quote = "There is a time for many words, and there is also a time for sleep.",
            readTimeMinutes = 7,
            coverUrl = cover("9780140268867"),
        ),
    )
}
