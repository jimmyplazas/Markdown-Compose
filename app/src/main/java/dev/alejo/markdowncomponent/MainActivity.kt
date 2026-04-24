package dev.alejo.markdowncomponent

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.alejo.markdowncomponent.ui.theme.MarkdownComponentTheme

sealed class MarkdownBlock {
    data class Header(val text: String, val level: Int) : MarkdownBlock()
    data class Paragraph(val content: AnnotatedString) : MarkdownBlock()
    data class BulletList(val items: List<AnnotatedString>) : MarkdownBlock()
    data class CodeBlock(val code: String, val language: String? = null) : MarkdownBlock()
    object Divider : MarkdownBlock()
}

data class MarkdownStyle(
    val headerStyle: TextStyle,
    val bodyStyle: TextStyle,
    val linkStyle: TextStyle,
    val codeBlockStyle: TextStyle,
    val spacingBetweenElements: Dp = 12.dp,
    val codeBlockBackgroundColor: Color = Color(0xFFF5F7F9),
    val bulletColor: Color = Color.Gray
)

val LocalMarkdownStyle = staticCompositionLocalOf<MarkdownStyle> {
    error("No MarkdownStyle provided")
}

@Composable
fun defaultMarkdownStyle(): MarkdownStyle {
    val typography = MaterialTheme.typography
    val colorScheme = MaterialTheme.colorScheme

    return MarkdownStyle(
        headerStyle = typography.headlineMedium.copy(
            color = colorScheme.onBackground, fontWeight = FontWeight.Bold
        ),
        bodyStyle = typography.bodyLarge.copy(
            color = colorScheme.onBackground
        ),
        linkStyle = typography.bodyLarge.copy(
            color = colorScheme.primary,
            textDecoration = TextDecoration.Underline,
            fontWeight = FontWeight.Medium
        ),
        codeBlockStyle = typography.bodyMedium.copy(
            fontFamily = FontFamily.Monospace,
            color = Color(0xFF2E3440)
        ),
        codeBlockBackgroundColor = colorScheme.surfaceVariant.copy(alpha = 0.5f),
        bulletColor = colorScheme.primary
    )
}

fun String.toAnnotatedString(
    style: MarkdownStyle,
    onLinkClicked: (link: String) -> Unit = {}
): AnnotatedString {
    val rawText = this
    return buildAnnotatedString {
        val pattern = Regex(
            """(\*\*[\s\S]+?\*\*)|""" +
                    """(\*[\s\S]+?\*)|""" +
                    """(\[!?[^\]]*?\]\(https?://[^\)]+?\))"""
        )
        val matches = pattern.findAll(rawText)

        var lastCursor = 0

        matches.forEach { match ->
            append(rawText.substring(lastCursor, match.range.first))

            val matchValue = match.value
            when {
                matchValue.startsWith("**") -> {
                    withStyle(style.bodyStyle.copy(fontWeight = FontWeight.Bold).toSpanStyle()) {
                        append(matchValue.removeSurrounding("**"))
                    }
                }

                matchValue.startsWith("*") -> {
                    withStyle(style.bodyStyle.copy(fontStyle = FontStyle.Italic).toSpanStyle()) {
                        append(matchValue.removeSurrounding("*"))
                    }
                }

                matchValue.startsWith("[") -> {
                    val linkText = matchValue.substringAfter("[").substringBefore("]")
                    val url = matchValue.substringAfter("(").substringBefore(")")

                    pushLink(
                        LinkAnnotation.Url(
                            url = url,
                            styles = TextLinkStyles(style = style.linkStyle.toSpanStyle()),
                            linkInteractionListener = { annotation ->
                                val link = (annotation as? LinkAnnotation.Url)?.url
                                if (link != null) {
                                    onLinkClicked(link)
                                }
                            }
                        )
                    )
                    append(linkText)
                    pop()
                }
            }
            lastCursor = match.range.last + 1
        }

        if (lastCursor < rawText.length) {
            append(rawText.substring(lastCursor))
        }
    }
}

object MarkdownParser {

    fun parse(
        raw: String,
        style: MarkdownStyle,
        onLinkClicked: (link: String) -> Unit
    ): List<MarkdownBlock> {
        val blocks = mutableListOf<MarkdownBlock>()
        val lines = raw.lines()

        var index = 0
        while (index < lines.size) {
            val line = lines[index]

            when {
                line.startsWith("#") -> {
                    blocks.add(mapHeader(line))
                    index++
                }

                line.startsWith("```") -> {
                    val codeContent = mutableListOf<String>()
                    val lang = line.removePrefix("```").trim()
                    index++
                    while (index < lines.size && !lines[index].startsWith("```")) {
                        codeContent.add(lines[index])
                        index++
                    }
                    blocks.add(MarkdownBlock.CodeBlock(codeContent.joinToString("\n"), lang))
                    index++
                }

                line.trim().startsWith("- ") || line.trim().startsWith("* ") -> {
                    val listItems = mutableListOf<AnnotatedString>()
                    while (index < lines.size && (lines[index].trim()
                            .startsWith("- ") || lines[index].trim().startsWith("* "))
                    ) {
                        val bulletText = lines[index].trim().substring(2)
                        listItems.add(bulletText.toAnnotatedString(style))
                        index++
                    }
                    blocks.add(MarkdownBlock.BulletList(listItems))
                }

                line.isBlank() -> {
                    index++
                }

                else -> {
                    blocks.add(
                        MarkdownBlock.Paragraph(
                            line.toAnnotatedString(
                                style = style,
                                onLinkClicked = { link -> onLinkClicked(link) }
                            )
                        )
                    )
                    index++
                }
            }
        }
        return blocks
    }

    private fun mapHeader(line: String): MarkdownBlock.Header {
        val level = line.takeWhile { it == '#' }.length
        val content = line.drop(level).trim()
        return MarkdownBlock.Header(content, level.coerceIn(1, 6))
    }
}


@Composable
fun MarkdownRenderer(
    markdown: String,
    modifier: Modifier = Modifier,
    style: MarkdownStyle = defaultMarkdownStyle(),
    onLinkClicked: (link: String) -> Unit = {}
) {
    CompositionLocalProvider(LocalMarkdownStyle provides style) {
        val blocks = remember(markdown) {
            MarkdownParser.parse(
                raw = markdown,
                style = style,
                onLinkClicked = { link -> onLinkClicked(link) }
            )
        }

        LazyColumn(
            modifier = modifier.fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(style.spacingBetweenElements)
        ) {
            items(blocks) { block ->
                when (block) {
                    is MarkdownBlock.Header -> MarkdownHeader(block, style)
                    is MarkdownBlock.Paragraph -> MarkdownParagraph(block, style)
                    is MarkdownBlock.BulletList -> MarkdownList(block, style)
                    is MarkdownBlock.CodeBlock -> MarkdownCode(block, style)
                    MarkdownBlock.Divider -> HorizontalDivider(color = Color.LightGray)
                }
            }
        }
    }
}

@Composable
private fun MarkdownHeader(block: MarkdownBlock.Header, style: MarkdownStyle) {
    val headerSizeMultiplier = when (block.level) {
        1 -> 1.5f
        2 -> 1.4f
        3 -> 1.3f
        4 -> 1.2f
        5 -> 1.1f
        else -> 1.0f
    }

    Text(
        text = block.text, style = style.headerStyle.copy(
            fontSize = style.headerStyle.fontSize * headerSizeMultiplier,
            fontWeight = FontWeight.ExtraBold
        ),
        modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
    )
}

@Composable
private fun MarkdownList(block: MarkdownBlock.BulletList, style: MarkdownStyle) {
    Column {
        block.items.forEach { item ->
            Row(modifier = Modifier.padding(start = 8.dp, bottom = 4.dp)) {
                Text("• ", style = style.bodyStyle)
                Text(text = item, style = style.bodyStyle)
            }
        }
    }
}

@Composable
private fun MarkdownCode(block: MarkdownBlock.CodeBlock, style: MarkdownStyle) {
    Surface(
        color = Color(0xFFF5F5F5),
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = block.code, modifier = Modifier.padding(12.dp), style = style.bodyStyle.copy(
                fontFamily = FontFamily.Monospace, fontSize = 14.sp
            )
        )
    }
}

@Composable
fun MarkdownParagraph(
    block: MarkdownBlock.Paragraph,
    style: MarkdownStyle = LocalMarkdownStyle.current
) {
    SelectionContainer {
        Text(
            text = block.content,
            style = style.bodyStyle,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 2.dp)
        )
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MarkdownComponentTheme {

            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MarkdownExample() {
    val testMarkdown = """
    # Título Nivel 1 (H1)
    Este es un párrafo normal con **texto en negrita** para resaltar conceptos y *texto en cursiva* para énfasis.
    
    ## Título Nivel 2 (H2)
    Las listas son fundamentales para organizar información técnica:
    - Primer elemento de la lista.
    - Elemento con un [enlace a Google](https://google.com).
    - Elemento con **negrita interna**.
    
    ### Título Nivel 3 (H3)
    Antes, este es un [fake](enlace)
    Aquí tienes un ejemplo de cómo se ve el código fuente:
    
    ```kotlin
    fun main() {
        println("Hola, Android Senior Partner!")
    }
    ```
    
    #### Título Nivel 4 (H4)
    Podemos usar un separador visual para cambiar de contexto:
    
    ---
    
    ##### Título Nivel 5 (H5)
    Incluso párrafos largos para probar el `lineHeight` que configuramos arriba. Lorem ipsum dolor sit amet, consectetur adipiscing elit. Sed do eiusmod tempor incididunt ut labore et dolore magna aliqua.
    
    ###### Título Nivel 6 (H6)
    Finalmente, un recordatorio de que los enlaces como [este a la documentación](https://developer.android.com) deben verse consistentes.
""".trimIndent()

    val bodyStyle = TextStyle(
        fontSize = 10.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.5.sp,
        fontWeight = FontWeight.Normal,
        fontFamily = FontFamily.SansSerif,
        color = Color(0xFF212121)
    )

    val linkStyle = TextStyle(
        fontSize = 16.sp,
        color = Color(0xFF1A73E8),
        fontWeight = FontWeight.Bold,
        textDecoration = TextDecoration.Underline,
        letterSpacing = 0.5.sp
    )

    Scaffold(
        topBar = {
            TopAppBar(title = { Text("Markdown Viewer") })
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {

            MarkdownRenderer(
                markdown = stringResource(R.string.markdown_example),
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background),
                onLinkClicked = { link ->
                    println(link)
                    if (link.contains("google")) {
                        println("It's a Google Link")
                    }
                }
            )

            MarkdownRenderer(
                markdown = testMarkdown,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background),
                style = defaultMarkdownStyle().copy(
                    bodyStyle = bodyStyle,
                    linkStyle = linkStyle
                )
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
fun MarkdownExamplePreview() {
    MarkdownComponentTheme {
        MarkdownExample()
    }
}