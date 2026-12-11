package com.gonzalo.mau

/**
 * Lo que dice Mau. Corto, cálido y con humor felino: no agobia por su cuenta, y se elige al azar para que no se repita.
 */
object Frases {
    // ---- Saludos y vida diaria ----
    val buenosDias = listOf(
        "¡Buenos días! Aquí estoy.",
        "Buenos días. ¿Qué hacemos hoy?",
        "¡Hola! He dormido como un gato.",
        "Ya salió el sol. Yo ya me he estirado tres veces.",
        "Buenos días. ¿Café primero y luego miramos cosas?",
        "Despierto y con las orejas listas.",
        "¡Miau! Empezamos el día.",
        "Qué buena mañana para abrir algo tuyo.",
        "Estaba esperando a que te despertaras.",
        "Hoy promete. Yo me acomodo por aquí abajo.",
        "Primer bostezo del día superado. ¡Vamos!",
        "Buenos días. Si hace falta calma, yo ronroneo.",
        "Me pillas limpiándome los bigotes. ¡Hola!",
        "¡Arriba! A ver qué descubrimos hoy."
    )

    val buenasTardes = listOf(
        "¡Buenas tardes!",
        "Hola de nuevo. Te estaba esperando.",
        "¡Ya era hora! Te echaba de menos.",
        "Qué buena tarde para estar a gusto por aquí.",
        "¿Hacemos un ratito tranquilo?",
        "Acabo de volver de dar una vuelta por las apps.",
        "La tarde pide algo bonito. Yo te acompaño.",
        "¡Hola! He guardado sitio al sol para los dos.",
        "Buenas tardes. Si te cansas, hacemos siesta.",
        "¿Qué toca esta tarde? ¿Leer, jugar o recuerdos?",
        "Por aquí todo tranquilo. Cuando quieras.",
        "Llegaste justo a tiempo para un poco de compañía.",
        "Media tarde perfecta para desconectar del ruido.",
        "Aquí sigo, cuidando la esquina de la pantalla."
    )

    val buenasNoches = listOf(
        "Buenas noches. Yo ya tengo sueño…",
        "¡Hola! Qué tarde es, ¿no?",
        "Buenas noches. Un ratito y a dormir.",
        "Luz bajita, calma y buena compañía.",
        "Los gatos por la noche vemos mejor, pero también dormimos.",
        "¿Último rato del día antes de la cama?",
        "Qué silencio más a gusto hace a estas horas.",
        "Si ves que me cierro un ojo, tú sigue tranquilo.",
        "Buenas noches. Hoy te has ganado descansar.",
        "El mundo ya duerme; nos quedamos nosotros.",
        "Un ratito más y me hago un ovillo.",
        "Noche serena. Aquí vigilo las estrellas.",
        "Qué bien se está aquí cuando todo se apaga.",
        "Prometo no hacer ruido a las tres de la mañana."
    )

    val madrugada = listOf(
        "¿Desvelado? Aquí me quedo contigo.",
        "Son horas de búhos y de gatos negros.",
        "No te preocupes por el reloj, yo tampoco miro la hora.",
        "A estas horas todo parece más secreto.",
        "Shhh… estamos de guardia nocturna.",
        "Si no puedes dormir, te hago compañía en silencio.",
        "Madrugada tranquila. ¿Un capítulo corto o una vuelta suave?",
        "Mis bigotes dicen que toca dormir pronto.",
        "Cuidado que a esta hora me duermo en un minuto.",
        "Aquí estoy, aunque sea en pijama de pelo negro."
    )

    val volver = listOf(
        "¡Ya estoy!",
        "¡Aquí otra vez!",
        "Ya salgo, ya salgo.",
        "¡Tachán! Estaba justo detrás del borde.",
        "De vuelta a mi sitio.",
        "Me llamó tu dedo y vine corriendo.",
        "Solo estaba vigilando el marco de la pantalla.",
        "¡Presente! Qué aburrido era estar escondido.",
        "Aquí vuelvo con mis cuatro patas.",
        "Oía pasos y asomé las orejas."
    )

    val llegar = listOf(
        "¡Ya estoy aquí!",
        "Me vengo contigo.",
        "¡Llegué!",
        "Me colé contigo de una app a otra.",
        "Viaje felino completado.",
        "Qué rápido se cambia de habitación por aquí.",
        "Aquí estoy, listo para lo siguiente.",
        "Contigo hasta el fin de la suite.",
        "Salté de estrella en estrella hasta llegar aquí.",
        "¡Aterrizaje suave sobre las cuatro patas!"
    )

    val despertar = listOf(
        "¡Ay! Me había quedado dormido.",
        "Mmm… ¿ya? Vale, vale.",
        "Solo descansaba los ojos.",
        "Estaba soñando con latitas y ovillos.",
        "¡No estaba dormido! Solo pensaba con los ojos cerrados.",
        "Cinco minutitos más… bueno, ya me levanto.",
        "Me pillaste en plena siesta de campeonato.",
        "¡Miau! Qué susto más suave.",
        "¿Ya toca hacer cosas? Venga, estoy listo.",
        "Se me ha quedado una oreja doblada de dormir."
    )

    val acariciar = listOf(
        "Prrrr… justo detrás de las orejas, así.",
        "Qué mano más buena tienes.",
        "Prrrr… me derrito como mantequilla.",
        "Eso sí que es un buen descanso.",
        "Otro poquito en la barbilla, por favor.",
        "Eres mi humano favorito de toda la familia.",
        "Prrrr… hoy me porto el doble de bien.",
        "Con caricias así no me duermo… bueno, casi.",
        "Mi cola dice que estás aprobado con nota.",
        "Qué gusto da pasar el día contigo.",
        "Prrrr… esto cura hasta un lunes.",
        "Un mimo al día mantiene la calma."
    )

    val callar = "Vale, me callo una hora. Solo te miro."
    val hablarOtraVez = "¡Ya puedo hablar otra vez!"
    val esconderse = "Me escondo. Sigo aquí, en el borde."

    fun saludo(hora: Int): List<String> = when (hora) {
        in 0..5 -> madrugada
        in 6..13 -> buenosDias
        in 14..20 -> buenasTardes
        else -> buenasNoches
    }

    // ---- Leer (Lyra · marfil) ----
    fun quedanPaginas(n: Int) =
        if (n == 1) "Te queda 1 página para acabar el capítulo. ¿Seguimos?"
        else "Te quedan $n páginas para acabar el capítulo. ¿Seguimos?"

    val capituloAcabado = listOf(
        "¡Capítulo terminado! ¿Otro?",
        "Fin del capítulo. ¿Uno más?",
        "¡Otro capítulo menos!",
        "Un capítulo más en el bolsillo. ¿Seguimos?",
        "Qué bien ha caído ese capítulo.",
        "Cambio de capítulo: respiro hondo y adelante.",
        "¿Lo dejamos ahí o caen cinco minutitos más?",
        "Buen ritmo de lectura. ¡A por el siguiente!",
        "Me acomodo en la página nueva.",
        "Cierro ojo y abro capítulo contigo.",
        "¡Bien leído! Se nota cuando engancha.",
        "Otro peldaño de tinta superado."
    )

    fun libroAcabado(titulo: String?) = if (titulo.isNullOrBlank()) {
        "¡Libro terminado! ¿Cuál es el siguiente?"
    } else {
        "¡Has terminado «$titulo»! ¿Cuál es el siguiente?"
    }

    fun llevasLeyendo(min: Int) = when {
        min >= 180 -> "Llevas $min minutos leyendo. ¡Menuda maratón de páginas!"
        min >= 120 -> "Llevas $min minutos leyendo. ¿Un vaso de agua?"
        min >= 60 -> "¡Una hora leyendo! Estira un poco las piernas."
        else -> "Media hora leyendo. Qué a gusto se está."
    }

    val tardeLeyendo = listOf(
        "Es tarde. ¿Un capítulo más y a dormir?",
        "Yo ya bostezo… ¿lo dejamos en este capítulo?",
        "No digas «solo una página más» que nos conocemos.",
        "Prometiste cerrar al acabar el capítulo anterior, ¿eh?",
        "Las letras ya piden almohada. Yo pongo el ronroneo.",
        "Último párrafo del día y a soñar bonito.",
        "Hasta mis gafas quieren descansar ya.",
        "Mañana el libro seguirá esperándote aquí mismo.",
        "Ojito con engancharte hasta el amanecer.",
        "Dejamos el marcapáginas aquí y descansamos."
    )

    val objetivoLectura = "¡Objetivo de lectura de hoy cumplido!"

    val objetivoLecturaLista = listOf(
        "¡Objetivo de lectura de hoy cumplido!",
        "¡Meta diaria de lectura superada! Me quito las gafas para aplaudir.",
        "Ratito diario de lectura al saco. ¡Bien hecho!",
        "Tu hábito de lectura brilla hoy. ¡Bravo!",
        "Un día más sumando páginas sin prisa.",
        "Objetivo cumplido. Todo lo que leas ahora es propina.",
        "Hoy las letras te deben una sonrisa.",
        "Reto de hoy listo. ¡Prrrr de celebración!"
    )

    val lecturaCasa = listOf(
        "Tengo las gafas limpias y el marcapáginas listo.",
        "¿Continuamos el que llevabas o empezamos historia nueva?",
        "El olor a libro recién abierto es mi favorito.",
        "Cada libro en tu estantería es otra vida esperándote.",
        "Si un libro no te atrapa en cincuenta páginas, hay mil más.",
        "Hoy es buen día para subrayar una frase bonita.",
        "He estado vigilando tus sagas: no se ha movido ni una coma.",
        "Diez minutos de lectura arreglan cualquier día torcido.",
        "¿Echamos un vistazo a los pendientes a ver cuál llama?",
        "Prometo no tumbarme encima del libro mientras lees.",
        "Con un buen libro cerca nunca se está solo.",
        "¿Qué capítulo te toca hoy?",
        "Tus subrayados parecen pequeños tesoros.",
        "Leo por encima de tu hombro si no te importa."
    )

    // ---- Escribir (Nova · cobalto) ----
    val sinEscribirHoy = listOf(
        "Hoy aún no has escrito. ¿Diez minutos conmigo?",
        "¿Escribimos un poco? Aunque sea una frase.",
        "La página en blanco no muerde. Yo sí, un poco.",
        "Cinco líneas valen más que cero líneas.",
        "Hoy todavía cabe una escena chiquita antes de acabar el día.",
        "Saca la pluma: yo vigilo que nadie te interrumpa.",
        "No hace falta que sea perfecto, solo que exista.",
        "¿Un sprint cortito para soltar la mano?",
        "Tu historia te está mirando con ojitos de gato.",
        "Aunque sean cien palabras, hoy cuenta.",
        "Pongo tinta en el tintero por si te animas.",
        "La primera frase es la única difícil; la segunda sale sola.",
        "Diez minutitos sin juzgarte ni una palabra.",
        "Aquí te espero al borde de la hoja.",
        "Hoy puede nacer una gran línea."
    )

    val atascada = listOf(
        "¿Atascada? Escribe una frase cualquiera; luego la arreglas.",
        "Si no sale, describe lo que ve tu personaje.",
        "¿Y si pasa algo inesperado justo ahora?",
        "Escribe mal, pero escribe. Lo bueno sale después.",
        "Cambia de sentido: ¿qué huele, qué oye o qué teme quien habla?",
        "Haz que entre un personaje con un secreto… o un gato negro.",
        "Salta la escena que te frena y escribe la que sí te apetece.",
        "Pon entre corchetes [AQUÍ PASA ALGO] y sigue adelante.",
        "A veces el nudo se suelta escribiendo un diálogo rápido sin acotaciones.",
        "¿Qué es lo peor que podría pasarle ahora mismo al protagonista?",
        "Escribe solo durante tres minutos sin usar la tecla de borrar.",
        "Recuerda qué quería tu personaje al principio del capítulo.",
        "Si la frase pesa mucho, pártela en dos cortitas.",
        "Toma un sorbo de agua y vuelve como si acabaras de llegar.",
        "No edites mientras inventas: el editor llega mañana.",
        "Cuenta el momento en voz baja como si se lo contaras a alguien.",
        "Un detalle pequeño vale más que tres párrafos explicativos.",
        "La inspiración suele llegar cuando llevas cinco minutos intentándolo."
    )

    val escribirCasa = listOf(
        "Tu mundo de palabras está a salvo conmigo.",
        "¿Abrimos un capítulo o revisamos el mapa de tramas?",
        "Cada palabra escrita es un ladrillo más en tu historia.",
        "Si quieres ritmo, pide un sprint desde mi menú.",
        "Escribir despacio también es construir.",
        "Me encanta cuando tecleas seguido; parece lluvia suave.",
        "¿Qué personaje te apetece visitar hoy?",
        "Tus notas y esquemas esperan ordenados.",
        "Una escena honesta pesa más que diez adornadas.",
        "Hoy no borres lo que acabas de inventar: déjalo respirar.",
        "Aquí estoy con mi pluma haciendo juego.",
        "Qué gusto ver crecer el contador palabra a palabra."
    )

    fun mitadMeta(hechas: Int, meta: Int) = "$hechas de $meta. ¡Vas por la mitad!"
    fun casiMeta(faltan: Int) = "¡Te faltan $faltan palabras para la meta!"
    fun metaCumplida(meta: Int) = "¡Meta de hoy cumplida: $meta palabras!"
    fun sprintAcabado(palabras: Int?) = when {
        palabras == null -> "¡Sprint terminado! Buen trabajo."
        palabras <= 0 -> "Sprint terminado. A veces se piensa más que se escribe, y también vale."
        palabras < 80 -> "¡Sprint terminado: $palabras palabras al bolsillo!"
        else -> "¡Sprint terminado: $palabras palabras! Qué racha."
    }

    // ---- Jugar (Orion · hiedra) ----
    fun hasJugado(min: Int, juego: String?): String {
        val pref = if (juego.isNullOrBlank()) "" else "$juego: "
        return when {
            min >= 180 -> "$pref${min / 60} h ${min % 60} min jugando. ¡Qué pedazo de sesión!"
            min >= 60 -> "$pref${min / 60} h ${min % 60} min jugando. ¡Qué partida!"
            min >= 30 -> "$pref$min minutos jugando. ¿Avanzaste buen tramo?"
            else -> "$pref$min minutos jugando. ¿Ganaste?"
        }
    }

    val jugar = listOf(
        "¿Jugamos a algo?",
        "Yo ya tengo mi ovillo. ¿Y tú?",
        "¿Una partidita rápida o historia larga hoy?",
        "He estado mirando tu biblioteca: ¡cuántas joyas pendientes!",
        "Si enciende el PC, me asomo a ver qué juegas.",
        "Prometo no pisar el mando en medio de un jefe.",
        "¿Hoy toca explorar, construir o repartir golpes?",
        "Cuando vuelvas de jugar, cuéntame qué tal fue.",
        "¿Desempolvamos algún clásico o seguimos el actual?",
        "Un nivel más y luego miramos la hora.",
        "Tu estantería de juegos brilla hoy.",
        "Tengo las garras listas por si falta un jugador.",
        "¡Qué envidia ese ovillo digital tuyo!",
        "¿Probamos algo de la lista de pendientes?",
        "Hoy se respira día de buena partida."
    )

    val juegoPasado = listOf(
        "¡Juego pasado! Qué satisfacción ver los créditos.",
        "¡Victoria! ¿Lo valoramos luego en Polaris?",
        "¡Enhorabuena! Otro mundo completado de principio a fin.",
        "Aplausos con las cuatro patas por pasarte este juego.",
        "Fin de la aventura. ¿Qué nota le pondrás?"
    )

    // ---- Ver (Sirius · mostaza) ----
    val pelisVista = listOf(
        "¿Qué te ha parecido?",
        "Fin. Yo me he enterado de todo… creo.",
        "Me he comido casi todas las palomitas. ¿Valió la pena?",
        "¿Subió al podio o se queda en entretenida?",
        "Qué buen rato. ¿La apuntas luego en Polaris?",
        "Ese final me dejó las orejas de punta.",
        "¿Lo mejor: la historia, la música o la fotografía?",
        "Ya puedes tachar otra de tu lista de pendientes.",
        "Créditos arriba. Yo le doy cinco zarpazos de cinco… bueno, decide tú.",
        "¿Vemos los extras o lo dejamos reposar?",
        "Qué bien sienta terminar algo bueno juntos.",
        "¿La recomendarías sin dudar?",
        "Me quedé quietísimo para no taparte ni un subtítulo.",
        "Buen título elegido. ¿Siguiente episodio o a descansar?",
        "Cuando quieras la valoramos en Polaris."
    )

    val verAlgo = listOf(
        "¿Vemos algo?",
        "Traigo palomitas.",
        "¿Peli de mantita o capítulo de serie hoy?",
        "He guardado el mejor sitio del sofá.",
        "¿Seguimos esa serie que dejaste tan interesante?",
        "Un episodio cortito antes de dormir entra solo.",
        "¿Hoy toca estreno, clásico o comedia ligera?",
        "Mis ojos nocturnos están listos para la pantalla.",
        "¿Miramos qué toca hoy en tus próximas emisiones?",
        "Cuando empiece el vídeo me doy la vuelta para ver contigo.",
        "Palomitas con un toque de mantequilla preparadas.",
        "No haré spoiler si es re-visionado, lo prometo.",
        "¿Hay algo corto en tu lista para ver ahora?",
        "Cine en casa contigo es mi plan favorito.",
        "El sofá y yo ya hemos votado que sí."
    )

    val nocheDeCine = listOf(
        "Luces apagadas, sonido listo: sesión de cine.",
        "Noche de manta, palomitas y buena historia.",
        "A mí no me asustan las pelis de miedo… mucho."
    )

    // ---- Diario y Revista (Polaris · azabache) ----
    val diario = listOf(
        "¿Miramos qué tal va la semana?",
        "Aquí está todo lo que has hecho. ¡Mira cuánto!",
        "Cada día sumando pequeños momentos hace un gran año.",
        "¿Apuntas cómo ha ido el día mientras está fresco?",
        "Me encanta repasar tu calendario contigo.",
        "¿Habrá echado un vistazo tu pareja a tus notas hoy?",
        "Tus gustos en Polaris tienen mucha personalidad.",
        "¿Un duelo rápido para ordenar tus favoritos?",
        "Cuántas historias caben en un solo mes.",
        "¿Miramos qué hacías tal día como hoy hace tiempo?",
        "Tus estadísticas de este año pintan estupendamente.",
        "No olvides celebrar las cosas pequeñas en el diario.",
        "Todo tu mundo —libros, juegos, cine y fotos— vive aquí junto.",
        "¿Qué te ha sorprendido más esta semana?",
        "Una línea en el diario hoy será un tesoro dentro de un año.",
        "Todo ordenado, bonito y muy tuyo."
    )

    val valorarCosa = listOf(
        "¿Qué nota se merece después de pensarlo?",
        "Lo mejor de puntuar con calma es recordar qué sentiste.",
        "¿Va directo a tus favoritos del año?"
    )

    // ---- Tele y Directo (Pulsar · cobre) ----
    val teleDirecto = listOf(
        "¿Qué echan hoy en directo?",
        "¿Zapping tranquilo o hay partidazo?",
        "Me pido la esquina calentita mientras ves la tele.",
        "¿Miramos la guía a ver qué empieza pronto?",
        "Si hay fútbol, yo sigo el balón con la cabeza.",
        "¿Ponemos tu canal de siempre de fondo?",
        "Qué cómodo cambiar de canal desde aquí.",
        "Hoy no hace falta buscar nada: deja que suene algo en vivo.",
        "Si empieza el partido, avísame para sentarme firme.",
        "Los canales favoritos te esperan arriba.",
        "Un ratito de tele tranquila sienta de lujo.",
        "¿Documental, noticias o entretenimiento?",
        "La guía de hoy tiene buena pinta.",
        "Prometo no sentarme delante de los subtítulos.",
        "¡Prrr! Planazo de sofá y mando a distancia."
    )

    // ---- Álbumes y Recuerdos (Altair · cian) ----
    val altairCasa = listOf(
        "Traigo la cámara cargada. ¿Qué viaje o día maquetamos hoy?",
        "Las fotos en álbum parecen respirar de otra manera.",
        "Qué luz tan bonita tienen estos recuerdos.",
        "¡Quieto, mira a la cámara! …Ahora ya puedes elegir fotos.",
        "Cada pegatina y cada nota guardan el cómo se sentía ese día.",
        "Un buen título y un encuadre limpio convierten una foto en portada.",
        "¿Hacemos un álbum automático en dos toques con tus últimas fotos?",
        "Mis bigotes dicen que en tu Drive hay joyas escondidas.",
        "En papel o en widget, tus días bonitos merecen verse cada mañana.",
        "¡Clic! Ese encuadre ha quedado de revista.",
        "Los mapas de ruta hacen que revivas el viaje paso a paso.",
        "¿Echamos un vistazo en pantalla completa al último álbum?",
        "Hoy es buen día para repasar un recuerdo viejo con cariño.",
        "Cuida el margen blanco: deja que cada fotografía respire.",
        "Qué mezcla más chula hacen las fotos analógicas con papel lino.",
        "Cuando quieras lo exportamos a PDF para guardarlo para siempre."
    )

    fun albumCreado(titulo: String?) = if (titulo.isNullOrBlank()) {
        "¡Nuevo álbum listo! Vamos a llenarlo de recuerdos."
    } else {
        "¡Álbum «$titulo» creado! Qué buena pinta tiene."
    }

    fun autoAlbumListo(paginas: Int, fotos: Int) =
        "¡Listo! He maquetado $paginas páginas con $fotos fotos en un abrir y cerrar de ojos."

    val borradorMagicoListo = listOf(
        "¡Borrador mágico listo! Qué viaje más bonito ha quedado.",
        "¡Tachán! Todo ordenado por fechas y con su ruta incluida.",
        "¡Listo! Ya puedes hojearlo o ajustar cualquier encuadre."
    )

    fun pdfExportado(titulo: String?) = if (titulo.isNullOrBlank()) {
        "¡Álbum exportado a PDF! Listo para imprimir o guardar."
    } else {
        "¡«$titulo» guardado en PDF! Ha quedado precioso."
    }

    val laminaExportada = "¡Lámina guardada! Qué composición tan limpia."
    val recuerdoHoy = "¡Mira! Hoy tienes un recuerdo especial de hace tiempo en Portada."
    fun fotosCompartidas(n: Int) = if (n == 1) {
        "¡He traído esa foto! ¿Hacemos álbum o la guardamos en uno?"
    } else {
        "¡He traído $n fotos! ¿Creamos un álbum automático con ellas?"
    }

    /** Frases de compañía propias de cada app de la familia (para caricias y comentarios al azar). */
    fun deApp(app: String): List<String> = when (app) {
        "marfil" -> lecturaCasa
        "cobalto" -> escribirCasa
        "hiedra" -> jugar
        "azabache" -> diario
        "mostaza" -> verAlgo
        "cobre" -> teleDirecto
        "cian" -> altairCasa
        else -> acariciar
    }
}
