package io.thernal.otto.core.designsystem.components.markdown

import kotlin.test.Test
import kotlin.test.assertEquals

class MarkdownPlainTextTest {
    @Test
    fun markdownIsTakenOut() {
        val markdown = """
            ## Done

            The **rules** are `deployed`; see [the log](https://x.y).

            - one
              - nested
            - [x] two
            1. first

            | Case | Result |
            |---|---|
            | a | ok |

            ```sh
            cargo test
            ```

            > a *quote*
        """.trimIndent()

        assertEquals(
            expected = "Done\nThe rules are deployed; see the log.\n• one\n• nested\n• ☑ two\n• first\n" +
                "Case · Result\na · ok\ncargo test\na quote",
            actual = markdownPlainText(markdown),
        )
    }

    @Test
    fun plainTextStays() {
        assertEquals(
            expected = "my_file_name.rs and 2 * 3 * 4",
            actual = markdownPlainText("my_file_name.rs and 2 * 3 * 4"),
        )
    }

    @Test
    fun codeKeepsWhatIsInIt() {
        assertEquals(expected = "run **kwargs now", actual = markdownPlainText("run `**kwargs` **now**"))
    }
}
