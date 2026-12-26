package dev.vitreo.launcher.keyboard

import android.text.InputType
import java.util.Locale

internal fun allowsPredictions(type: Int, options: Int) =
    plainProse(type) && !privateEditor(type, options) &&
        type and (InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or InputType.TYPE_TEXT_FLAG_AUTO_COMPLETE) == 0

internal data class Suggestion(val word: String, val suffix: String)

// Only the current editor supplies personal vocabulary. Never retain the surrounding text.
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
        salud información pregunta respuesta reunión disponible confirmar esperando gracias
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
        because another also only other been working coming sure new day best world
    """.trim().split(Regex("\\s+"))
    private val next = mapOf(
        "es" to mapOf("hola" to "cómo buenos qué", "buenos" to "días", "buenas" to "tardes noches",
            "muchas" to "gracias veces", "nos" to "vemos hablamos", "hasta" to "luego mañana pronto",
            "cómo" to "estás va te", "qué" to "tal haces pasa", "por" to "favor supuesto aquí",
            "te" to "quiero llamo veo", "voy" to "a llegando", "feliz" to "cumpleaños año"),
        "en" to mapOf("hello" to "there world everyone", "good" to "morning night evening",
            "thank" to "you", "see" to "you", "how" to "are is was", "are" to "you we they",
            "happy" to "birthday new", "talk" to "to soon", "thanks" to "for again")
    )

    fun suggest(before: String, locale: Locale): List<Suggestion> {
        val prefix = before.takeLastWhile { it.isLetter() }
        val context = before.dropLast(prefix.length)
        if (context.lastOrNull()?.let { !it.isWhitespace() && it !in "¿¡(“" } == true) return emptyList()
        val previous = context.trimEnd().takeLastWhile { it.isLetter() }.lowercase(locale)
        val dictionary = when (locale.language) {
            "es" -> spanish
            "en" -> english
            else -> emptyList()
        }
        val likely = next[locale.language]?.get(previous)?.split(' ').orEmpty()
        val local = if (prefix.isEmpty()) emptyList() else context.split(' ', '\n', '\t')
            .asReversed().filter { it.length in 3..32 && it.all(Char::isLetter) }
        return (likely.asSequence() + local.asSequence() + dictionary.asSequence())
            .filter { it.length > prefix.length && it.startsWith(prefix, ignoreCase = true) }
            .distinctBy { it.lowercase(locale) }.take(3).map {
                val tail = it.drop(prefix.length)
                val suffix = if (prefix.length > 1 && prefix.all(Char::isUpperCase)) tail.uppercase(locale) else tail
                Suggestion(prefix + suffix, suffix)
            }.toList()
    }
}
