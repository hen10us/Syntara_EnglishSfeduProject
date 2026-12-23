package ru.sfedu.syntara.data.local

import ru.sfedu.syntara.domain.model.GrammarExample
import ru.sfedu.syntara.domain.model.GrammarTopic

/**
 * Built-in structured offline grammar and lexical reference guide.
 */
object GrammarCatalog {
    val categories: List<String> = listOf(
        "Времена",
        "Артикли и предлоги",
        "Конструкции",
        "Лексика и фразы"
    )

    val topics: List<GrammarTopic> = listOf(
        GrammarTopic(
            id = "present_simple_vs_continuous",
            category = "Времена",
            level = "A1",
            title = "Present Simple vs Present Continuous",
            summary = "Когда использовать регулярные действия, а когда процессы прямо сейчас.",
            formula = "Simple: S + V1(s/es)   |   Continuous: S + am/is/are + V-ing",
            explanation = "Present Simple описывает привычки, расписания и общеизвестные факты. Present Continuous используется для действий в момент речи и временных ситуаций.",
            keyRules = listOf(
                "Слова-маркеры Simple: always, usually, every day, often, seldom.",
                "Слова-маркеры Continuous: now, at the moment, right now, currently.",
                "Глаголы состояния (know, believe, want, like) обычно не используются в Continuous."
            ),
            examples = listOf(
                GrammarExample("I review flashcards every morning.", "Я повторяю карточки каждое утро."),
                GrammarExample("I am reviewing a new deck right now.", "Я повторяю новую колоду прямо сейчас."),
                GrammarExample("Water boils at 100 degrees Celsius.", "Вода кипит при 100 градусах Цельсия.")
            ),
            commonMistake = "Неверно: «I am knowing this word». Верно: «I know this word»."
        ),
        GrammarTopic(
            id = "past_simple_vs_present_perfect",
            category = "Времена",
            level = "A2",
            title = "Past Simple vs Present Perfect",
            summary = "Разница между завершённым временем в прошлом и результатом к настоящему моменту.",
            formula = "Past Simple: S + V2/V-ed   |   Present Perfect: S + have/has + V3",
            explanation = "Если указано точное время в прошлом (yesterday, in 2024, two days ago) — выбирайте Past Simple. Если важен результат сейчас или опыт без точной даты — Present Perfect.",
            keyRules = listOf(
                "Past Simple отвечает на вопрос «Когда?» (last week, yesterday).",
                "Present Perfect отвечает на вопрос «Каков результат?» (already, yet, just, ever, never).",
                "С предлогом since/for для длящегося до сих пор состояния используется Present Perfect."
            ),
            examples = listOf(
                GrammarExample("We finished the prototype yesterday.", "Мы закончили прототип вчера."),
                GrammarExample("We have already finished the prototype.", "Мы уже закончили прототип (он готов сейчас)."),
                GrammarExample("Have you ever visited London?", "Ты когда-нибудь бывал в Лондоне?")
            ),
            commonMistake = "Неверно: «I have seen him yesterday». Верно: «I saw him yesterday»."
        ),
        GrammarTopic(
            id = "future_forms",
            category = "Времена",
            level = "A2",
            title = "Способы выражения будущего времени",
            summary = "Will, be going to и Present Continuous для планов, прогнозов и решений.",
            formula = "will + V1   |   am/is/are + going to + V1",
            explanation = "В английском выбор будущей формы зависит от степени запланированности: спонтанные решения — will, намерения — going to, точные договорённости — Present Continuous.",
            keyRules = listOf(
                "Will: обещания, спонтанные решения в момент речи, прогнозы на основе мнения.",
                "Be going to: заранее принятое намерение или очевидный прогноз по признакам.",
                "Present Continuous: зафиксированная встреча с датой/местом."
            ),
            examples = listOf(
                GrammarExample("I will send you the link right now.", "Я отправлю тебе ссылку прямо сейчас."),
                GrammarExample("She is going to learn 20 new words today.", "Она собирается выучить 20 новых слов сегодня."),
                GrammarExample("We are meeting the supervisor at 3 PM.", "Мы встречаемся с руководителем в 15:00.")
            ),
            commonMistake = "Не используйте will после if/when в придаточных времени: «When I arrive» (не will arrive)."
        ),
        GrammarTopic(
            id = "articles_a_an_the",
            category = "Артикли и предлоги",
            level = "A1",
            title = "Артикли a / an / the и нулевой артикль",
            summary = "Базовая система определённости существительных в английском языке.",
            formula = "a/an (любой один)   |   the (конкретный)   |   Ø (вообще / мн. ч.)",
            explanation = "Артикль a/an ставится перед исчисляемыми существительными в единственном числе при первом упоминании. Артикль the указывает на конкретный предмет, понятный собеседникам.",
            keyRules = listOf(
                "a перед согласным звуком (a university), an перед гласным звуком (an hour).",
                "the используется с уникальными объектами (the sun) и превосходной степенью (the best).",
                "Нулевой артикль — для обобщений во множественном числе и неисчисляемых понятий (Music helps focus)."
            ),
            examples = listOf(
                GrammarExample("I created a custom deck for IT terms.", "Я создал пользовательскую колоду для IT-терминов."),
                GrammarExample("The deck contains twelve cards.", "Эта колода содержит двенадцать карточек."),
                GrammarExample("Practice builds lasting confidence.", "Практика формирует прочную уверенность.")
            ),
            commonMistake = "Выбор a/an зависит от звука, а не буквы: «an honest answer», «a useful tool»."
        ),
        GrammarTopic(
            id = "prepositions_in_on_at",
            category = "Артикли и предлоги",
            level = "A1",
            title = "Предлоги времени и места: IN, ON, AT",
            summary = "Пирамида от широких периодов и пространств к точным точкам.",
            formula = "IN (месяцы/годы/города) → ON (дни/поверхности) → AT (точное время/точка)",
            explanation = "Запоминайте предлоги как масштаб карты: in — самый крупный масштаб (внутри границ), on — линия или поверхность (дни, улицы), at — конкретная точка.",
            keyRules = listOf(
                "IN: in October, in 2026, in the morning, in Taganrog, in a room.",
                "ON: on Monday, on November 12th, on the table, on the screen.",
                "AT: at 9:00, at night, at the airport, at university, at home."
            ),
            examples = listOf(
                GrammarExample("The presentation starts at 10:30 on Friday.", "Презентация начинается в 10:30 в пятницу."),
                GrammarExample("The database runs locally on your phone.", "База данных работает локально на вашем телефоне."),
                GrammarExample("We began the project in October.", "Мы начали проект в октябре.")
            ),
            commonMistake = "Исключения: «at night», «on the weekend / at the weekend», «in the evening»."
        ),
        GrammarTopic(
            id = "modal_verbs",
            category = "Конструкции",
            level = "A2",
            title = "Модальные глаголы (can, must, should, might)",
            summary = "Выражение способности, обязанности, совета и вероятности.",
            formula = "S + modal + V1 (без to и без -s в 3-м лице)",
            explanation = "Модальные глаголы не изменяются по лицам и не требуют вспомогательного do/does в вопросах и отрицаниях.",
            keyRules = listOf(
                "can / could — умение, возможность, вежливая просьба.",
                "should — мягкий совет или рекомендация («следует»).",
                "must / have to — строгое правило или необходимость.",
                "may / might — вероятность («возможно»)."
            ),
            examples = listOf(
                GrammarExample("You should review difficult cards daily.", "Тебе следует повторять сложные карточки ежедневно."),
                GrammarExample("This app can work completely offline.", "Это приложение может работать полностью офлайн."),
                GrammarExample("The test might include typed questions.", "Тест может включать письменные вопросы.")
            ),
            commonMistake = "Неверно: «He musts to study». Верно: «He must study»."
        ),
        GrammarTopic(
            id = "conditionals_0_1_2",
            category = "Конструкции",
            level = "B1",
            title = "Условные предложения (Zero, First, Second)",
            summary = "Факты, реальные условия будущего и гипотетические ситуации.",
            formula = "0: If + V1, V1  |  1: If + V1, will + V1  |  2: If + V2, would + V1",
            explanation = "Тип условного предложения показывает, насколько реальным говорящий считает условие.",
            keyRules = listOf(
                "Zero Conditional — законы природы и стабильные правила.",
                "First Conditional — реальная ситуация в будущем и её вероятный исход.",
                "Second Conditional — воображаемая или маловероятная ситуация в настоящем/будущем."
            ),
            examples = listOf(
                GrammarExample("If you practice daily, your vocabulary grows fast.", "Если заниматься ежедневно, словарный запас растёт быстро."),
                GrammarExample("If I pass the test, I will unlock the next level.", "Если я сдам тест, я открою следующий уровень."),
                GrammarExample("If I had more time, I would learn a third language.", "Если бы у меня было больше времени, я бы выучил третий язык.")
            ),
            commonMistake = "В Second Conditional после if со всеми лицами часто используют were: «If I were you...»."
        ),
        GrammarTopic(
            id = "passive_voice",
            category = "Конструкции",
            level = "B1",
            title = "Пассивный залог (Passive Voice)",
            summary = "Фокус на самом действии или объекте, а не на его исполнителе.",
            formula = "S + to be (в нужном времени) + V3 (Past Participle)",
            explanation = "Пассивный залог незаменим в технических отчётах, академических текстах и документации, когда важнее результат действия.",
            keyRules = listOf(
                "Present Simple Passive: am/is/are + V3 (Data is stored locally).",
                "Past Simple Passive: was/were + V3 (The APK was tested).",
                "Исполнителя действия можно добавить через предлог by."
            ),
            examples = listOf(
                GrammarExample("All flashcards are stored in SQLite via Room.", "Все флэш-карточки хранятся в SQLite через Room."),
                GrammarExample("The interface was designed with Material 3.", "Интерфейс был спроектирован по Material 3."),
                GrammarExample("Results will be saved automatically.", "Результаты будут сохранены автоматически.")
            ),
            commonMistake = "Не забывайте глагол be: «The bug fixed» неверно; правильно — «The bug was fixed»."
        ),
        GrammarTopic(
            id = "phrasal_verbs_core",
            category = "Лексика и фразы",
            level = "B1",
            title = "Ключевые фразовые глаголы",
            summary = "Самые частые сочетания «глагол + предлог» в живой речи и работе.",
            formula = "Verb + Preposition/Adverb → Новое идиоматическое значение",
            explanation = "Фразовые глаголы делают речь естественной. Учите их сразу в контексте коротких предложений.",
            keyRules = listOf(
                "figure out — понять, разобраться в задаче.",
                "set up — настроить, организовать систему.",
                "carry on — продолжать начатое дело.",
                "look up — искать слово или справку в словаре.",
                "break down — разбить сложную задачу на части (или сломаться)."
            ),
            examples = listOf(
                GrammarExample("Let us break down the architecture into four modules.", "Давай разобьём архитектуру на четыре модуля."),
                GrammarExample("You can look up grammar rules offline anytime.", "Ты можешь посмотреть правила грамматики офлайн в любое время."),
                GrammarExample("We set up automated unit tests for the engine.", "Мы настроили автоматические модульные тесты для движка.")
            )
        ),
        GrammarTopic(
            id = "linking_words_academic",
            category = "Лексика и фразы",
            level = "B2",
            title = "Слова-связки для презентаций и эссе",
            summary = "Логические переходы: добавление, противопоставление, причина и вывод.",
            formula = "However / Therefore / Furthermore / In addition / Nevertheless",
            explanation = "Связки структурируют устную и письменную речь, помогая слушателю легко следить за ходом вашей аргументации.",
            keyRules = listOf(
                "Добавление: Furthermore, Moreover, In addition.",
                "Противопоставление: However, On the other hand, Nevertheless.",
                "Причина и следствие: Therefore, Consequently, As a result.",
                "Итог: In conclusion, To summarize, Overall."
            ),
            examples = listOf(
                GrammarExample("Offline mode removes network dependency; moreover, it improves speed.", "Офлайн-режим убирает зависимость от сети; более того, он повышает скорость."),
                GrammarExample("The task looked complex; however, clean layering simplified it.", "Задача выглядела сложной; однако чёткое разделение слоёв упростило её."),
                GrammarExample("In conclusion, regular micro-sessions maximize retention.", "В заключение, регулярные микросессии максимизируют запоминание.")
            )
        )
    )

    /** Finds a built-in grammar topic by its unique [topicId], or returns `null` if absent. */
    fun findById(topicId: String): GrammarTopic? = topics.firstOrNull { it.id == topicId }
}
