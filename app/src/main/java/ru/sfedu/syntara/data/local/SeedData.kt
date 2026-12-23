package ru.sfedu.syntara.data.local

import ru.sfedu.syntara.data.local.entity.DeckEntity
import ru.sfedu.syntara.data.local.entity.WordCardEntity

/** Pairing of a deck entity with its initial list of word cards for seeding or pack import. */
data class SeedDeckBundle(
    val deck: DeckEntity,
    val cards: List<WordCardEntity>
)

/**
 * Curated offline vocabulary decks (A1–B2, 70 cards) preloaded on first launch.
 */
object SeedData {

    /** Builds the default offline vocabulary deck bundles stamped with [now] creation offsets. */
    fun buildInitialDecks(now: Long = System.currentTimeMillis()): List<SeedDeckBundle> = listOf(
        SeedDeckBundle(
            deck = DeckEntity(
                title = "Базовый словарь A1",
                description = "Ключевые слова и глаголы для уверенного старта в английском языке.",
                levelTag = "A1",
                iconKey = "basics",
                accentHex = 0xFF0D7377,
                isBuiltIn = true,
                createdAt = now - 6_000L
            ),
            cards = listOf(
                card("achieve", "/əˈtʃiːv/", "достигать", "She worked hard to achieve her goal.", "Она упорно работала, чтобы достичь своей цели.", "verb"),
                card("choice", "/tʃɔɪs/", "выбор", "You made a very smart choice.", "Ты сделал очень разумный выбор.", "noun"),
                card("improve", "/ɪmˈpruːv/", "улучшать", "Daily reading helps improve vocabulary.", "Ежедневное чтение помогает улучшать словарный запас.", "verb"),
                card("habit", "/ˈhæb.ɪt/", "привычка", "Studying every morning is a great habit.", "Заниматься каждое утро — отличная привычка.", "noun"),
                card("reliable", "/rɪˈlaɪ.ə.bəl/", "надёжный", "He is a reliable teammate.", "Он надёжный товарищ по команде.", "adj"),
                card("schedule", "/ˈʃed.juːl/", "расписание", "Let me check my schedule for Friday.", "Дай мне проверить расписание на пятницу.", "noun"),
                card("explain", "/ɪkˈspleɪn/", "объяснять", "Could you explain this grammar rule again?", "Не могли бы вы снова объяснить это правило?", "verb"),
                card("curious", "/ˈkjʊə.ri.əs/", "любознательный", "Curious students ask thoughtful questions.", "Любознательные студенты задают вдумчивые вопросы.", "adj"),
                card("prepare", "/prɪˈpeər/", "готовиться", "We need to prepare for the exam.", "Нам нужно подготовиться к экзамену.", "verb"),
                card("effort", "/ˈef.ət/", "усилие", "Consistent effort brings real progress.", "Последовательные усилия приносят реальный прогресс.", "noun"),
                card("solution", "/səˈluː.ʃən/", "решение", "They found a simple solution quickly.", "Они быстро нашли простое решение.", "noun"),
                card("confident", "/ˈkɒn.fɪ.dənt/", "уверенный", "Practice makes you feel more confident.", "Практика помогает чувствовать себя увереннее.", "adj"),
                card("compare", "/kəmˈpeər/", "сравнивать", "Compare both translations carefully.", "Внимательно сравни оба перевода.", "verb"),
                card("attention", "/əˈten.ʃən/", "внимание", "Pay close attention to word stress.", "Обращай пристальное внимание на ударение в словах.", "noun")
            )
        ),
        SeedDeckBundle(
            deck = DeckEntity(
                title = "Путешествия и транспорт",
                description = "Лексика для аэропорта, бронирования отелей и ориентирования в новом городе.",
                levelTag = "A2",
                iconKey = "travel",
                accentHex = 0xFFD95D39,
                isBuiltIn = true,
                createdAt = now - 5_000L
            ),
            cards = listOf(
                card("boarding", "/ˈbɔː.dɪŋ/", "посадка на рейс", "Boarding starts twenty minutes before departure.", "Посадка начинается за двадцать минут до вылета.", "noun"),
                card("departure", "/dɪˈpɑː.tʃər/", "отправление", "Check the departure board for your gate.", "Проверьте табло отправлений, чтобы узнать выход.", "noun"),
                card("luggage", "/ˈlʌɡ.ɪdʒ/", "багаж", "Keep your hand luggage under the seat.", "Держите ручную кладь под сиденьем.", "noun"),
                card("itinerary", "/aɪˈtɪn.ər.ər.i/", "маршрут поездки", "We planned a five-day itinerary across Italy.", "Мы составили пятидневный маршрут по Италии.", "noun"),
                card("destination", "/ˌdes.tɪˈneɪ.ʃən/", "пункт назначения", "Our final destination is London.", "Наш конечный пункт назначения — Лондон.", "noun"),
                card("currency", "/ˈkʌr.ən.si/", "валюта", "Where can I exchange local currency?", "Где я могу обменять местную валюту?", "noun"),
                card("customs", "/ˈkʌs.təmz/", "таможня", "Passing through customs took ten minutes.", "Прохождение таможни заняло десять минут.", "noun"),
                card("reservation", "/ˌrez.əˈveɪ.ʃən/", "бронирование", "I have a hotel reservation under my name.", "У меня бронь в отеле на моё имя.", "noun"),
                card("delayed", "/dɪˈleɪd/", "задержанный", "The train was delayed due to heavy rain.", "Поезд задержали из-за сильного дождя.", "adj"),
                card("landmark", "/ˈlænd.mɑːk/", "достопримечательность", "This bridge is the city's famous landmark.", "Этот мост — знаменитая достопримечательность города.", "noun"),
                card("commute", "/kəˈmjuːt/", "поездка на работу", "Her daily commute by metro takes half an hour.", "Её ежедневная поездка на метро занимает полчаса.", "noun"),
                card("arrival", "/əˈraɪ.vəl/", "прибытие", "The arrival hall was bright and spacious.", "Зал прибытия был светлым и просторным.", "noun"),
                card("ticket", "/ˈtɪk.ɪt/", "билет", "Keep your digital ticket ready at the gate.", "Держите электронный билет наготове у выхода.", "noun")
            )
        ),
        SeedDeckBundle(
            deck = DeckEntity(
                title = "IT и программирование",
                description = "Профессиональные термины программной инженерии, алгоритмов и мобильной разработки.",
                levelTag = "B1",
                iconKey = "tech",
                accentHex = 0xFF0369A1,
                isBuiltIn = true,
                createdAt = now - 4_000L
            ),
            cards = listOf(
                card("deploy", "/dɪˈplɔɪ/", "развёртывать", "We deploy the release after all tests pass.", "Мы выкатываем релиз после прохождения всех тестов.", "verb"),
                card("repository", "/rɪˈpɒz.ɪ.tər.i/", "репозиторий", "Clone the repository before creating a branch.", "Клонируйте репозиторий перед созданием ветки.", "noun"),
                card("refactor", "/ˌriːˈfæk.tər/", "рефакторить", "Let us refactor this module for readability.", "Давай проведём рефакторинг этого модуля для читаемости.", "verb"),
                card("scalable", "/ˈskeɪ.lə.bəl/", "масштабируемый", "Clean architecture keeps the app scalable.", "Чистая архитектура делает приложение масштабируемым.", "adj"),
                card("debugging", "/ˌdiːˈbʌɡ.ɪŋ/", "отладка", "Good logging saves hours during debugging.", "Хорошее логирование экономит часы при отладке.", "noun"),
                card("constraint", "/kənˈstreɪnt/", "ограничение", "Offline storage solves the network constraint.", "Локальное хранилище решает ограничение сети.", "noun"),
                card("persistence", "/pəˈsɪs.təns/", "постоянное хранение", "Room provides reliable local persistence.", "Room обеспечивает надёжное локальное хранение.", "noun"),
                card("latency", "/ˈleɪ.tən.si/", "задержка отклика", "Local caching reduces screen latency.", "Локальное кэширование снижает задержку экрана.", "noun"),
                card("immutable", "/ɪˈmjuː.tə.bəl/", "неизменяемый", "Immutable UI state prevents subtle bugs.", "Неизменяемое состояние UI предотвращает скрытые ошибки.", "adj"),
                card("dependency", "/dɪˈpen.dən.si/", "зависимость", "Keep every module dependency explicit.", "Делай каждую зависимость модуля явной.", "noun"),
                card("benchmark", "/ˈbentʃ.mɑːk/", "тест производительности", "Run a benchmark before optimizing prematurely.", "Запусти бенчмарк перед преждевременной оптимизацией.", "noun"),
                card("integrity", "/ɪnˈteɡ.rə.ti/", "целостность данных", "Foreign keys enforce database integrity.", "Внешние ключи гарантируют целостность базы данных.", "noun")
            )
        ),
        SeedDeckBundle(
            deck = DeckEntity(
                title = "Деловое общение",
                description = "Слова для переговоров, презентаций, рабочих писем и командного взаимодействия.",
                levelTag = "B1",
                iconKey = "business",
                accentHex = 0xFFB57B00,
                isBuiltIn = true,
                createdAt = now - 3_000L
            ),
            cards = listOf(
                card("deadline", "/ˈded.laɪn/", "крайний срок", "We delivered the prototype ahead of the deadline.", "Мы сдали прототип раньше крайнего срока.", "noun"),
                card("negotiate", "/nəˈɡəʊ.ʃi.eɪt/", "вести переговоры", "Both teams met to negotiate the scope.", "Обе команды встретились обсудить условия.", "verb"),
                card("stakeholder", "/ˈsteɪkˌhəʊl.dər/", "заинтересованная сторона", "Each stakeholder approved the specification.", "Каждая заинтересованная сторона одобрила ТЗ.", "noun"),
                card("feedback", "/ˈfiːd.bæk/", "обратная связь", "Constructive feedback accelerates team growth.", "Конструктивная обратная связь ускоряет рост команды.", "noun"),
                card("milestone", "/ˈmaɪl.stəʊn/", "ключевой этап", "Passing beta testing was our main milestone.", "Прохождение бета-теста стало нашим главным этапом.", "noun"),
                card("proposal", "/prəˈpəʊ.zəl/", "предложение", "Her design proposal won unanimous support.", "Её дизайн-предложение получило единогласную поддержку.", "noun"),
                card("collaborate", "/kəˈlæb.ə.reɪt/", "сотрудничать", "Designers and engineers collaborate daily.", "Дизайнеры и инженеры сотрудничают ежедневно.", "verb"),
                card("priority", "/praɪˈɒr.ə.ti/", "приоритет", "User accessibility is our top priority.", "Доступность для пользователей — наш главный приоритет.", "noun"),
                card("agenda", "/əˈdʒen.də/", "повестка встречи", "Please review the meeting agenda beforehand.", "Пожалуйста, ознакомьтесь с повесткой заранее.", "noun"),
                card("outcome", "/ˈaʊt.kʌm/", "итоговый результат", "We measured the outcome after two sprints.", "Мы оценили итоговый результат через два спринта.", "noun")
            )
        ),
        SeedDeckBundle(
            deck = DeckEntity(
                title = "Повседневные фразы",
                description = "Естественные глаголы и выражения, которые носители используют каждый день.",
                levelTag = "A2",
                iconKey = "phrases",
                accentHex = 0xFF15803D,
                isBuiltIn = true,
                createdAt = now - 2_000L
            ),
            cards = listOf(
                card("figure out", "/ˈfɪɡ.ər aʊt/", "разобраться", "I finally figured out how this formula works.", "Я наконец разобрался, как работает эта формула.", "phrase"),
                card("catch up", "/kætʃ ʌp/", "наверстать", "Let us grab coffee and catch up soon.", "Давай выпьем кофе и скоро наверстаем общение.", "phrase"),
                card("look forward", "/lʊk ˈfɔː.wəd/", "ждать с нетерпением", "I look forward to presenting our project.", "Я с нетерпением жду защиты нашего проекта.", "phrase"),
                card("run out", "/rʌn aʊt/", "закончиться", "Do not let your battery run out before class.", "Не дай батарее разрядиться до пары.", "phrase"),
                card("keep track", "/kiːp træk/", "отслеживать", "This chart helps you keep track of progress.", "Этот график помогает отслеживать прогресс.", "phrase"),
                card("make sense", "/meɪk sens/", "иметь смысл", "Everything makes sense after reading examples.", "Всё становится понятным после примеров.", "phrase"),
                card("carry on", "/ˈkær.i ɒn/", "продолжать", "Take a short break and then carry on.", "Сделай короткий перерыв, а затем продолжай.", "phrase"),
                card("turn out", "/tɜːn aʊt/", "оказаться", "The test turned out easier than expected.", "Тест оказался проще, чем ожидалось.", "phrase"),
                card("get used to", "/ɡet juːst tuː/", "привыкнуть к", "You quickly get used to spaced repetition.", "К интервальному повторению быстро привыкаешь.", "phrase"),
                card("point out", "/pɔɪnt aʊt/", "указать на", "The reviewer pointed out a subtle edge case.", "Ревьюер указал на тонкий крайний случай.", "phrase"),
                card("on purpose", "/ɒn ˈpɜː.pəs/", "намеренно", "She left that note on purpose.", "Она оставила эту заметку намеренно.", "phrase")
            )
        ),
        SeedDeckBundle(
            deck = DeckEntity(
                title = "Академический английский",
                description = "Лексика для научных статей, курсовых работ, эссе и экзаменов B2.",
                levelTag = "B2",
                iconKey = "academic",
                accentHex = 0xFF334155,
                isBuiltIn = true,
                createdAt = now - 1_000L
            ),
            cards = listOf(
                card("hypothesis", "/haɪˈpɒθ.ə.sɪs/", "гипотеза", "The experiment confirmed our initial hypothesis.", "Эксперимент подтвердил нашу исходную гипотезу.", "noun"),
                card("evidence", "/ˈev.ɪ.dəns/", "доказательство", "Support every argument with empirical evidence.", "Подкрепляйте каждый аргумент эмпирическими данными.", "noun"),
                card("coherent", "/kəʊˈhɪə.rənt/", "связный, логичный", "Her essay presents a coherent structure.", "В её эссе представлена логичная структура.", "adj"),
                card("evaluate", "/ɪˈvæl.ju.eɪt/", "оценивать", "We evaluate models using clear metrics.", "Мы оцениваем модели по чётким метрикам.", "verb"),
                card("significant", "/sɪɡˈnɪf.ɪ.kənt/", "значительный", "Daily drills yield a significant improvement.", "Ежедневные тренировки дают значительный прогресс.", "adj"),
                card("methodology", "/ˌmeθ.əˈdɒl.ə.dʒi/", "методология", "Chapter two describes the testing methodology.", "Вторая глава описывает методику испытаний.", "noun"),
                card("synthesize", "/ˈsɪn.θə.saɪz/", "обобщать", "Try to synthesize findings from multiple papers.", "Постарайтесь обобщить выводы из разных статей.", "verb"),
                card("criterion", "/kraɪˈtɪə.ri.ən/", "критерий", "Accuracy is the primary acceptance criterion.", "Точность — главный критерий приёмки.", "noun"),
                card("comprehensive", "/ˌkɒm.prɪˈhen.sɪv/", "всесторонний", "They prepared a comprehensive project report.", "Они подготовили всесторонний отчёт по проекту.", "adj"),
                card("retention", "/rɪˈten.ʃən/", "запоминание, удержание", "Active recall boosts long-term word retention.", "Активное воспроизведение усиливает долгосрочное запоминание.", "noun")
            )
        )
    )

    private fun card(
        english: String,
        transcription: String,
        russian: String,
        exampleEn: String,
        exampleRu: String,
        partOfSpeech: String
    ) = WordCardEntity(
        deckId = 0L,
        english = english,
        transcription = transcription,
        russian = russian,
        exampleEn = exampleEn,
        exampleRu = exampleRu,
        partOfSpeech = partOfSpeech
    )
}
