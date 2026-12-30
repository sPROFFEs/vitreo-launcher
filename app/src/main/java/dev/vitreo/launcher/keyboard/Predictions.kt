package dev.vitreo.launcher.keyboard

import android.text.InputType
import java.util.Locale

internal fun allowsPredictions(type: Int, options: Int) =
    plainProse(type) && !privateEditor(type, options) &&
        type and (InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or InputType.TYPE_TEXT_FLAG_AUTO_COMPLETE) == 0

internal data class Suggestion(val word: String, val original: String)

internal data class WordEdit(val original: String, val replacement: String)

internal fun personalWords(text: String) = text.lineSequence().map { it.trim() }
    .filter { it.isNotEmpty() }.distinctBy { it.lowercase() }.toList()

// Only explicitly saved words persist across fields.
internal object Predictions {
    private val spanish = """
        que de la el en un una los las para por con cómo como gracias hola tengo está estoy
        bien buenos buenas días tardes noches mañana hoy ahora luego nos vemos mucho muchas
        puedes puedo cuando quieras quiero hacer tiempo casa trabajo también tienes
        todo todos hasta después siempre nunca dónde qué aquí ahí este esta esto eso hay
        más menos muy pero porque sin desde sobre entre hemos vamos venir ir salir llegar
        pronto tarde noche día semana finde domingo sábado viernes lunes martes miércoles jueves
        claro vale perfecto acuerdo perdón genial saludos abrazo gracias igualmente encanta
        feliz cumpleaños cariño amor suerte cuidado mejor bonito bonita gustaría necesito
        saber hablar llamar escribir enviar mensaje foto fotos vídeo teléfono número dirección
        encontrar ver mirar probar revisar pensar parece decir dicho cuenta momento rato minutos
        horas hora antes todavía alguien nadie gente amigos familia comida comer cenar café
        ciudad camino coche puerta tienda dinero comprar problema problemas aplicación teclado
        pantalla internet ordenador correo contraseña importante bueno buena nuevo nueva verdad
        entonces así casi solo otra otro cada podría debería estaba estamos haciendo
        falta hecho hace sale pasa puede tener bastante algo nada también entiendo entendido
        salud información pregunta respuesta reunión disponible confirmar esperando mundo personas
        pero perro peso paso cosa caso parte para paraíso saber comer casa caro amor roma algo lago
        nosotros vosotros ellos ellas estás están tú dónde cuando cuándo puedes podido puedo después
    """.trim().split(Regex("\\s+")).distinct()
    private val english = """
        the and you that this for with have are can will would what when where how hello
        thanks thank good morning afternoon evening night today tomorrow yesterday now later
        soon see your welcome very much please sorry happy birthday love friend friends home
        work time there here some from about into more just like know think want need should
        could going come back call send message phone number email address photo video picture
        keyboard screen check help meeting available update information great fine perfect
        okay sounds really well doing done looking waiting getting ready make take give find
        first last next week weekend monday tuesday wednesday thursday friday saturday sunday
        minutes hours before after tonight always never right left again still already better
        beautiful nice amazing everyone everything anything something someone question answer
        form quiet quite trial trail read dear three there their here hear where were who why definitely receive
        because another also only other been working coming sure new day best world
    """.trim().split(Regex("\\s+"))
    private val next = mapOf(
        "es" to mapOf("hola" to "cómo buenos qué", "buenos" to "días", "buenas" to "tardes noches",
            "muchas" to "gracias veces", "nos" to "vemos hablamos", "hasta" to "luego mañana pronto",
            "cómo" to "estás va te", "qué" to "tal haces pasa", "por" to "favor supuesto aquí",
            "te" to "quiero llamo veo", "voy" to "a llegando", "feliz" to "cumpleaños año"),
        "en" to mapOf("hello" to "there world everyone", "good" to "morning night evening",
            "thank" to "you", "see" to "you", "how" to "are is was", "are" to "you we they",
            "happy" to "birthday new", "talk" to "to soon", "thanks" to "for again"),
        "fr" to mapOf("merci" to "beaucoup pour", "bonne" to "journée soirée nuit", "je" to "suis vais veux"),
        "de" to mapOf("guten" to "morgen tag abend", "vielen" to "dank", "ich" to "bin habe werde"),
        "pt" to mapOf("bom" to "dia trabalho", "boa" to "tarde noite", "muito" to "obrigado obrigada bem"),
        "it" to mapOf("grazie" to "mille per", "buona" to "giornata sera notte", "come" to "stai va"),
        "nl" to mapOf("dank" to "je u", "tot" to "morgen straks ziens"),
        "ru" to mapOf("доброе" to "утро", "спасибо" to "большое за"),
        "ar" to mapOf("السلام" to "عليكم", "صباح" to "الخير", "شكرا" to "جزيلا"),
        "tr" to mapOf("teşekkür" to "ederim", "iyi" to "akşamlar geceler günler"),
        "pl" to mapOf("dzień" to "dobry", "dziękuję" to "bardzo za")
    )

    private val typos = mapOf(
        "en" to mapOf("teh" to "the", "adn" to "and", "hte" to "the", "taht" to "that",
            "helo" to "hello", "helllo" to "hello", "thier" to "their", "recieve" to "receive",
            "becuase" to "because", "wiht" to "with", "youre" to "you're", "dont" to "don't",
            "tommorow" to "tomorrow", "im" to "I'm", "isnt" to "isn't", "wasnt" to "wasn't",
            "didnt" to "didn't", "doesnt" to "doesn't", "definately" to "definitely"),
        "es" to mapOf("qeu" to "que", "qe" to "que", "porqe" to "porque", "grcias" to "gracias",
            "holaa" to "hola", "hpla" to "hola", "hols" to "hola", "gracuas" to "gracias",
            "tambien" to "también", "estan" to "están", "dias" to "días", "despues" to "después",
            "manana" to "mañana", "aqui" to "aquí", "todavia" to "todavía", "asi" to "así",
            "telefono" to "teléfono", "facil" to "fácil", "dificil" to "difícil", "rapido" to "rápido",
            "movil" to "móvil", "reunion" to "reunión", "aplicacion" to "aplicación",
            "informacion" to "información", "espanol" to "español", "porfavor" to "por favor",
            "dia" to "día", "corazon" to "corazón", "adios" to "adiós", "camion" to "camión",
            "cancion" to "canción", "pagina" to "página", "proximo" to "próximo", "ultimo" to "último",
            "musica" to "música", "direccion" to "dirección", "numero" to "número",
            "contrasena" to "contraseña", "miercoles" to "miércoles", "sabado" to "sábado"),
        "fr" to mapOf("ca" to "ça", "tres" to "très", "bcp" to "beaucoup", "merçi" to "merci"),
        "pt" to mapOf("voce" to "você", "nao" to "não", "tambem" to "também", "obrigdo" to "obrigado"),
        "de" to mapOf("dsa" to "das", "udn" to "und", "nciht" to "nicht", "fürh" to "früh"),
        "it" to mapOf("perche" to "perché", "piu" to "più", "grazzie" to "grazie")
    )

    private fun dictionary(locale: Locale) = when (locale.language) {
        "es" -> spanish
        "en" -> english
        else -> emptyList()
    }

    private fun validBoundary(context: String) =
        context.isEmpty() || context.last().isWhitespace() || context.last() in "¿¡(“"

    private fun correction(lower: String, locale: Locale, index: WordIndex?): String? {
        typos[locale.language]?.get(lower)?.let { return it }
        val words = dictionary(locale)
        if (lower.length < 4 || lower in words || index?.contains(lower) == true ||
            !lower.all { it.isLetter() }) return null
        var found: String? = null
        for (i in 0 until lower.lastIndex) {
            val candidate = if (lower[i] == lower[i + 1]) {
                // A single repeated key is common. Keep short words and intentional emphasis.
                if (lower.length < 6 || (i > 0 && lower[i - 1] == lower[i]) ||
                    lower.getOrNull(i + 2) == lower[i]) continue
                lower.removeRange(i, i + 1)
            } else {
                lower.substring(0, i) + lower[i + 1] + lower[i] + lower.substring(i + 2)
            }
            if (candidate in words || index?.contains(candidate) == true) {
                if (found != null) return null
                found = candidate
            }
        }
        return found
    }

    fun automaticEdit(before: String, locale: Locale, options: KeyboardOptions, personal: List<String>,
                      index: WordIndex? = null): WordEdit? {
        if (!options.predictions || (!options.autocorrect && !options.autocomplete)) return null
        val word = before.takeLastWhile { it.isWordPart() }
        if (word.length !in 2..40 || !isDictionaryWord(word) || !validBoundary(before.dropLast(word.length))) return null
        if (word.drop(1).any { it.isUpperCase() } || personal.any { it.equals(word, true) }) return null
        val lower = word.lowercase(locale)
        if (options.autocorrect) {
            correction(lower, locale, index)?.let { return WordEdit(word, it.matchCase(word, locale)) }
        }
        if (!options.autocomplete || word.length < options.completionLength ||
            lower in dictionary(locale) || index?.contains(lower) == true) return null
        val matches = (personal.asSequence() + dictionary(locale).asSequence())
            .filter { it.lowercase(locale).startsWith(lower) } + (index?.completions(lower) ?: emptySequence())
        val match = matches.distinctBy { it.lowercase(locale) }.singleOrNull() ?: return null
        return WordEdit(word, match.matchCase(word, locale))
    }

    fun suggest(before: String, locale: Locale, personal: List<String> = emptyList(),
                nextWords: Boolean = true, index: WordIndex? = null): List<Suggestion> {
        val prefix = before.takeLastWhile { it.isWordPart() }
        val context = before.dropLast(prefix.length)
        if (!validBoundary(context) || prefix.length > 40 || (prefix.isEmpty() && !nextWords)) return emptyList()
        val previous = context.trimEnd().takeLastWhile { it.isWordPart() }.lowercase(locale)
        val likely = if (nextWords) next[locale.language]?.get(previous)?.split(' ').orEmpty() else emptyList()
        if (prefix.isEmpty()) return likely.map { Suggestion(it, "") }
        if (!prefix.first().isLetter()) return emptyList()
        val lower = prefix.lowercase(locale)
        val key = lookupKey(lower)
        val local = context.split(' ', '\n', '\t').asReversed().filter { it.length in 3..32 && isDictionaryWord(it) }
        fun Sequence<String>.matches() = filter { lookupKey(it.lowercase(locale)).startsWith(key) }
        val saved = personal.any { it.equals(prefix, true) }
        val fix = if (saved) null else correction(lower, locale, index)
        // Filter known misspellings from subtitle lists without filtering the user's dictionary.
        val knownTypos = typos[locale.language].orEmpty()
        val ranked = sequence {
            yieldAll(index?.nearby(lower, saved).orEmpty().filterNot { it in knownTypos })
        }
        return (personal.asSequence().matches() + listOfNotNull(fix).asSequence() +
            likely.asSequence().matches() + local.asSequence().matches() +
            dictionary(locale).asSequence().filter { it.startsWith(lower) } + ranked)
            .filter { it.lowercase(locale) != lower && (!saved || it.startsWith(prefix, true)) }
            .distinctBy { it.lowercase(locale) }.take(3)
            .map { Suggestion(it.matchCase(prefix, locale), prefix) }.toList()
    }
}
