package io.github.davshn.anduril

// The MIME types a file input's accept list asks for, as the document picker wants them: comma-joined entries are
// split, extensions such as .pdf become their type through `typeOf`, and an empty or unknown list allows any file.
object Accept {
    private const val ANY = "*/*"

    fun mimeTypes(accept: Array<String>, typeOf: (String) -> String?): Array<String> {
        val types = accept.asSequence()
            .flatMap { it.split(',') }
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }
            .mapNotNull { entry -> if (entry.startsWith('.')) typeOf(entry.drop(1)) else entry.takeIf { '/' in it } }
            .distinct()
            .toList()
        return (types.ifEmpty { listOf(ANY) }).toTypedArray()
    }
}
