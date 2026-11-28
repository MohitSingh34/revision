package com.example.revision.ui.components

import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

object MarkdownHtmlBuilder {

    fun toHtml(markdown: String, isDark: Boolean): String {
        val textColor = if (isDark) "#F2ECF5" else "#1F1A24"
        val mutedColor = if (isDark) "#B5AABF" else "#6E6570"
        val codeBg = if (isDark) "#1E1A24" else "#EFE7E0"
        val borderColor = if (isDark) "#3A3245" else "#E3D9D0"
        val accentColor = if (isDark) "#8373B8" else "#4B3F72"

        val mermaidInit = if (isDark) {
            """
            theme: 'base',
            securityLevel: 'loose',
            themeVariables: {
                darkMode: true,
                background: '#0d1117',
                primaryColor: '#1c3554',
                primaryTextColor: '#e6edf3',
                primaryBorderColor: '#58a6ff',
                secondaryColor: '#2d1f4e',
                secondaryTextColor: '#e6edf3',
                secondaryBorderColor: '#a371f7',
                tertiaryColor: '#193b2a',
                tertiaryTextColor: '#e6edf3',
                tertiaryBorderColor: '#3fb950',
                lineColor: '#79c0ff',
                clusterBkg: '#161b22',
                clusterBorder: '#388bfd',
                edgeLabelBackground: '#161b22',
                nodeTextColor: '#e6edf3'
            }
            """.trimIndent()
        } else {
            """
            theme: 'base',
            securityLevel: 'loose',
            themeVariables: {
                darkMode: false,
                primaryColor: '#DFD8F2',
                primaryTextColor: '#1F1A24',
                primaryBorderColor: '#4B3F72',
                secondaryColor: '#FCEBD8',
                secondaryBorderColor: '#F39C4F',
                tertiaryColor: '#E5F2EA',
                tertiaryBorderColor: '#2E8B57',
                lineColor: '#4B3F72',
                clusterBkg: '#FAF6F2',
                clusterBorder: '#8373B8'
            }
            """.trimIndent()
        }

        val bodyHtml = convertMarkdownToHtml(markdown, isDark)

        return """
            <!DOCTYPE html>
            <html>
            <head>
                <meta name="viewport" content="width=device-width, initial-scale=1.0, minimum-scale=0.5, maximum-scale=8.0, user-scalable=yes">
                <script>
                    window.MathJax = {
                        tex: {
                            inlineMath: [['$', '$'], ['\\(', '\\)']],
                            displayMath: [['$$', '$$'], ['\\[', '\\]']]
                        }
                    };
                </script>
                <script id="MathJax-script" async src="https://cdn.jsdelivr.net/npm/mathjax@3/es5/tex-chtml.js"></script>
                <script src="https://cdn.jsdelivr.net/npm/mermaid@11/dist/mermaid.min.js"></script>
                <script>
                    function wireDiagramClicks() {
                        if (!window.AndroidDiagramBridge) return;
                        document.querySelectorAll('.mermaid, .excalidraw-wrap, img').forEach(function(el, idx) {
                            if (el.dataset.zoomWired) return;
                            el.dataset.zoomWired = '1';
                            el.style.cursor = 'zoom-in';
                            el.addEventListener('click', function(ev) {
                                ev.stopPropagation();
                                var label = el.getAttribute('alt') || (el.classList.contains('mermaid') ? 'Mermaid Diagram' : (el.classList.contains('excalidraw-wrap') ? 'Excalidraw Diagram' : 'Diagram #' + (idx + 1)));
                                window.AndroidDiagramBridge.openZoom(label, el.outerHTML);
                            });
                        });
                    }
                    document.addEventListener("DOMContentLoaded", function() {
                        if (window.mermaid) {
                            window.mermaid.initialize({ startOnLoad: true, $mermaidInit });
                            setTimeout(wireDiagramClicks, 400);
                        }
                        wireDiagramClicks();
                    });
                </script>
                <style>
                    body {
                        font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, Helvetica, Arial, sans-serif;
                        background-color: transparent;
                        color: $textColor;
                        line-height: 1.55;
                        font-size: 15px;
                        margin: 0;
                        padding: 0;
                        word-wrap: break-word;
                    }
                    h1, h2, h3, h4 { color: $accentColor; margin: 12px 0 6px 0; }
                    hr { border: 0; border-top: 1px solid $borderColor; margin: 12px 0; }
                    pre {
                        background: $codeBg;
                        border: 1px solid $borderColor;
                        padding: 10px;
                        border-radius: 8px;
                        overflow-x: auto;
                        font-size: 13px;
                    }
                    code {
                        font-family: monospace;
                        background: $codeBg;
                        padding: 2px 5px;
                        border-radius: 4px;
                        font-size: 0.92em;
                    }
                    pre code { background: transparent; padding: 0; }
                    blockquote {
                        border-left: 3px solid $accentColor;
                        margin: 8px 0;
                        padding: 4px 12px;
                        color: $mutedColor;
                    }
                    table { border-collapse: collapse; width: 100%; margin: 10px 0; font-size: 13.5px; }
                    th, td { border: 1px solid $borderColor; padding: 6px 8px; text-align: left; }
                    th { background: $codeBg; font-weight: 700; }
                    ul, ol { padding-left: 20px; margin: 6px 0; }
                    .lang-badge {
                        font-size: 11px;
                        color: $mutedColor;
                        text-transform: uppercase;
                        margin-bottom: 4px;
                        display: block;
                    }
                    .callout {
                        border-left: 4px solid $accentColor;
                        background: $codeBg;
                        border-radius: 8px;
                        padding: 8px 12px;
                        margin: 8px 0;
                    }
                    .callout.tip, .callout.hint, .callout.success, .callout.check, .callout.done { border-left-color: #3FB950; }
                    .callout.tip .callout-title, .callout.hint .callout-title, .callout.success .callout-title, .callout.check .callout-title, .callout.done .callout-title { color: #3FB950; }
                    .callout.important, .callout.example { border-left-color: #A371F7; }
                    .callout.important .callout-title, .callout.example .callout-title { color: #A371F7; }
                    .callout.warning, .callout.question, .callout.help, .callout.faq { border-left-color: #D29922; }
                    .callout.warning .callout-title, .callout.question .callout-title, .callout.help .callout-title, .callout.faq .callout-title { color: #D29922; }
                    .callout.caution, .callout.danger, .callout.error, .callout.failure, .callout.fail, .callout.missing, .callout.bug { border-left-color: #F85149; }
                    .callout.caution .callout-title, .callout.danger .callout-title, .callout.error .callout-title, .callout.failure .callout-title, .callout.fail .callout-title, .callout.missing .callout-title, .callout.bug .callout-title { color: #F85149; }
                    .callout.abstract, .callout.summary, .callout.tldr, .callout.info, .callout.todo { border-left-color: #39C5CF; }
                    .callout.abstract .callout-title, .callout.summary .callout-title, .callout.tldr .callout-title, .callout.info .callout-title, .callout.todo .callout-title { color: #39C5CF; }
                    .callout.quote, .callout.cite { border-left-color: $mutedColor; }
                    .callout.quote .callout-title, .callout.cite .callout-title { color: $mutedColor; }
                    .callout-title {
                        font-size: 12px;
                        font-weight: 700;
                        text-transform: uppercase;
                        color: $accentColor;
                        margin-bottom: 4px;
                    }
                    .mermaid, .excalidraw-wrap {
                        background: $codeBg;
                        border: 1px solid $borderColor;
                        border-radius: 8px;
                        padding: 8px;
                        overflow-x: auto;
                        margin: 8px 0;
                    }
                    .excalidraw-wrap svg {
                        max-width: 100%;
                        height: auto;
                        display: block;
                        margin: 0 auto;
                    }
                    .markmap-wrap {
                        background: $codeBg;
                        border: 1px solid $borderColor;
                        border-radius: 8px;
                        padding: 10px 12px;
                        margin: 8px 0;
                    }
                    .mm-node details {
                        margin-left: 12px;
                        border-left: 2px solid $accentColor;
                        padding-left: 10px;
                        margin-top: 4px;
                    }
                    .mm-node summary {
                        cursor: pointer;
                        font-weight: 700;
                        padding: 3px 0;
                        list-style: none;
                    }
                    .mm-leaf {
                        margin-left: 14px;
                        padding: 2px 0;
                        font-size: 13.5px;
                        color: $textColor;
                    }
                </style>
            </head>
            <body>$bodyHtml</body>
            </html>
        """.trimIndent()
    }

    private fun escapeHtml(text: String): String {
        return text
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
    }

    private fun renderMarkmapToHtml(rawMd: String, isDark: Boolean): String {
        data class Node(val label: String, val level: Int, val children: MutableList<Node> = mutableListOf())
        val root = Node("Mindmap", 0)
        val stack = mutableListOf(root)
        val palette = if (isDark) {
            listOf("#58A6FF", "#A371F7", "#3FB950", "#F0B429", "#F778BA")
        } else {
            listOf("#0969DA", "#8250DF", "#1A7F37", "#9A6700", "#BF3989")
        }

        for (raw in rawMd.replace("\r\n", "\n").split("\n")) {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) continue
            val hMatch = Regex("^(#{1,6})\\s+(.+)$").find(trimmed)
            val bMatch = Regex("^(\\s*)[-*]\\s+(.+)$").find(raw)
            val level: Int
            val label: String
            when {
                hMatch != null -> {
                    level = hMatch.groupValues[1].length
                    label = hMatch.groupValues[2].trim()
                }
                bMatch != null -> {
                    level = 10 + (bMatch.groupValues[1].length / 2)
                    label = bMatch.groupValues[2].trim()
                }
                else -> {
                    level = 1
                    label = trimmed
                }
            }
            val node = Node(label, level)
            while (stack.size > 1 && stack.last().level >= level) {
                stack.removeAt(stack.lastIndex)
            }
            stack.last().children.add(node)
            stack.add(node)
        }

        fun buildNode(node: Node, depth: Int): String {
            val color = palette[depth % palette.size]
            if (node.children.isEmpty()) {
                return "<div class='mm-leaf'><span style='color:$color;font-weight:700;'>•</span> ${formatInline(node.label)}</div>"
            }
            val inner = node.children.joinToString("") { buildNode(it, depth + 1) }
            val openAttr = if (depth <= 1) " open" else ""
            return "<div class='mm-node'><details$openAttr style='border-left-color:$color;'><summary style='color:$color;'>▸ ${formatInline(node.label)}</summary>$inner</details></div>"
        }

        val content = root.children.joinToString("") { buildNode(it, 0) }
        return "<div class='markmap-wrap'>$content</div>"
    }

    private fun isLightHex(hex: String): Boolean {
        val clean = hex.removePrefix("#")
        if (clean.length != 6) return false
        val r = clean.substring(0, 2).toIntOrNull(16) ?: return false
        val g = clean.substring(2, 4).toIntOrNull(16) ?: return false
        val b = clean.substring(4, 6).toIntOrNull(16) ?: return false
        val lum = (0.299 * r + 0.587 * g + 0.114 * b)
        return lum > 145
    }

    private fun renderExcalidrawToSvg(rawJson: String, isDark: Boolean): String? {
        return runCatching {
            val root = JSONObject(rawJson)
            val arr = root.optJSONArray("elements") ?: return null
            var minX = Double.POSITIVE_INFINITY
            var minY = Double.POSITIVE_INFINITY
            var maxX = Double.NEGATIVE_INFINITY
            var maxY = Double.NEGATIVE_INFINITY
            val elems = mutableListOf<JSONObject>()
            for (i in 0 until arr.length()) {
                val el = arr.optJSONObject(i) ?: continue
                if (el.optBoolean("isDeleted", false)) continue
                elems.add(el)
                val x = el.optDouble("x", 0.0)
                val y = el.optDouble("y", 0.0)
                val w = el.optDouble("width", 0.0)
                val h = el.optDouble("height", 0.0)
                minX = min(minX, min(x, x + w))
                minY = min(minY, min(y, y + h))
                maxX = max(maxX, max(x, x + w))
                maxY = max(maxY, max(y, y + h))
            }
            if (elems.isEmpty() || !minX.isFinite()) return null
            val pad = 32.0
            val vbX = floor(minX - pad).toInt()
            val vbY = floor(minY - pad).toInt()
            val vbW = max(140, ceil(maxX - minX + pad * 2).toInt())
            val vbH = max(100, ceil(maxY - minY + pad * 2).toInt())
            val defaultStroke = if (isDark) "#93C5FD" else "#1E293B"
            val defaultText = if (isDark) "#E6EDF3" else "#1E293B"

            val svg = StringBuilder(
                """
                <div class='excalidraw-wrap'>
                <svg viewBox='$vbX $vbY $vbW $vbH'>
                <defs>
                  <marker id='exc-arrow' markerWidth='8' markerHeight='8' refX='6' refY='3' orient='auto'>
                    <path d='M0,0 L0,6 L7,3 z' fill='#93C5FD' />
                  </marker>
                </defs>
                """.trimIndent()
            )
            for (el in elems) {
                val type = el.optString("type")
                val x = el.optDouble("x", 0.0)
                val y = el.optDouble("y", 0.0)
                val w = el.optDouble("width", 0.0)
                val h = el.optDouble("height", 0.0)
                val rawStroke = el.optString("strokeColor", "")
                val stroke = if (rawStroke.isBlank() || rawStroke == "#000000" || rawStroke == "#1e1e1e") defaultStroke else rawStroke
                val rawBg = el.optString("backgroundColor", "transparent")
                val fill = if (rawBg.isBlank() || rawBg == "transparent") "none" else rawBg
                val sw = el.optDouble("strokeWidth", 2.0)
                val inlineLabel = el.optString("text", "").ifBlank {
                    el.optJSONObject("label")?.optString("text", "") ?: ""
                }

                when (type) {
                    "rectangle" -> {
                        val rx = if (el.has("roundness") && !el.isNull("roundness")) 8 else 6
                        svg.append("<rect x='$x' y='$y' width='${abs(w)}' height='${abs(h)}' rx='$rx' stroke='$stroke' stroke-width='$sw' fill='$fill'/>")
                    }
                    "ellipse" -> {
                        svg.append("<ellipse cx='${x + w / 2}' cy='${y + h / 2}' rx='${abs(w) / 2}' ry='${abs(h) / 2}' stroke='$stroke' stroke-width='$sw' fill='$fill'/>")
                    }
                    "diamond" -> {
                        val pts = "${x + w / 2},$y ${x + w},${y + h / 2} ${x + w / 2},${y + h} $x,${y + h / 2}"
                        svg.append("<polygon points='$pts' stroke='$stroke' stroke-width='$sw' fill='$fill'/>")
                    }
                    "line", "arrow" -> {
                        val ptsArr = el.optJSONArray("points")
                        val markerAttr = if (type == "arrow") " marker-end='url(#exc-arrow)'" else ""
                        if (ptsArr != null && ptsArr.length() >= 2) {
                            val pts = buildString {
                                for (k in 0 until ptsArr.length()) {
                                    val pt = ptsArr.optJSONArray(k) ?: continue
                                    if (isNotEmpty()) append(" ")
                                    append("${x + pt.optDouble(0, 0.0)},${y + pt.optDouble(1, 0.0)}")
                                }
                            }
                            svg.append("<polyline points='$pts' stroke='$stroke' stroke-width='$sw' fill='none'$markerAttr/>")
                        } else {
                            svg.append("<line x1='$x' y1='$y' x2='${x + w}' y2='${y + h}' stroke='$stroke' stroke-width='$sw'$markerAttr/>")
                        }
                    }
                    "text" -> {
                        val fs = el.optDouble("fontSize", 15.0)
                        inlineLabel.split("\n").forEachIndexed { idx, ln ->
                            svg.append("<text x='$x' y='${y + fs + idx * (fs * 1.25)}' fill='$defaultText' font-size='$fs' font-family='sans-serif' font-weight='600'>${escapeHtml(ln)}</text>")
                        }
                    }
                }

                // Render text attached to shapes or arrows (used by Excalidraw MCP)
                if (type != "text" && inlineLabel.isNotBlank()) {
                    val labelColor = if (fill != "none" && isLightHex(fill)) "#0F172A" else defaultText
                    val cx = x + w / 2.0
                    val cy = if (type == "arrow" || type == "line") y + h / 2.0 - 8.0 else y + h / 2.0 + 4.0
                    val fs = if (type == "arrow" || type == "line") 12.0 else 13.5
                    if (type == "arrow" || type == "line") {
                        svg.append("<rect x='${cx - 95}' y='${cy - 12}' width='190' height='18' rx='4' fill='${if (isDark) "#0D1117" else "#FFFFFF"}' fill-opacity='0.88'/>")
                    }
                    svg.append("<text x='$cx' y='$cy' fill='$labelColor' font-size='$fs' font-weight='600' text-anchor='middle' font-family='sans-serif'>${escapeHtml(inlineLabel)}</text>")
                }
            }
            svg.append("</svg></div>")
            svg.toString()
        }.getOrNull()
    }

    private fun convertMarkdownToHtml(input: String, isDark: Boolean): String {
        val lines = input.replace("\r\n", "\n").split("\n")
        val sb = StringBuilder()
        var i = 0

        while (i < lines.size) {
            val line = lines[i]
            val trimmed = line.trim()

            if (trimmed.startsWith("```")) {
                val codeLang = trimmed.removePrefix("```").trim().lowercase()
                val codeLines = mutableListOf<String>()
                i++
                while (i < lines.size && !lines[i].trim().startsWith("```")) {
                    codeLines.add(lines[i])
                    i++
                }
                i++
                val body = codeLines.joinToString("\n")
                when (codeLang) {
                    "mermaid" -> sb.append("<div class='mermaid'>${escapeHtml(body)}</div>")
                    "excalidraw" -> {
                        val svg = renderExcalidrawToSvg(body, isDark)
                        if (svg != null) sb.append(svg)
                        else sb.append("<pre><span class='lang-badge'>excalidraw</span><code>${escapeHtml(body)}</code></pre>")
                    }
                    else -> {
                        sb.append("<pre>")
                        if (codeLang.isNotEmpty()) sb.append("<span class='lang-badge'>${escapeHtml(codeLang)}</span>")
                        sb.append("<code>${escapeHtml(body)}</code></pre>")
                    }
                }
                continue
            }

            if (trimmed == "---" || trimmed == "***") {
                sb.append("<hr/>")
                i++
                continue
            }

            if (trimmed.startsWith(">")) {
                val quoteLines = mutableListOf<String>()
                while (i < lines.size && lines[i].trim().startsWith(">")) {
                    quoteLines.add(lines[i].trim().removePrefix(">").trimStart())
                    i++
                }
                val first = quoteLines.firstOrNull() ?: ""
                val calloutMatch = Regex("^\\[!([A-Za-z0-9_-]+)\\][+-]?\\s*(.*)$").find(first)
                if (calloutMatch != null) {
                    val kind = calloutMatch.groupValues[1].lowercase()
                    val title = calloutMatch.groupValues[2].trim()
                    val rest = quoteLines.drop(1).joinToString("\n")
                    sb.append("<div class='callout $kind'><div class='callout-title'>${kind.uppercase()}${if (title.isNotEmpty()) " · ${escapeHtml(title)}" else ""}</div>")
                    if (rest.isNotBlank()) sb.append(convertMarkdownToHtml(rest, isDark))
                    sb.append("</div>")
                } else {
                    sb.append("<blockquote>${formatInline(quoteLines.joinToString("<br/>"))}</blockquote>")
                }
                continue
            }

            if (trimmed.contains("|") && i + 1 < lines.size && Regex("^\\s*\\|?[\\s:-]+\\|[\\s|:-]*$").matches(lines[i + 1])) {
                val splitRow = { r: String -> r.trim().removePrefix("|").removeSuffix("|").split("|").map { it.trim() } }
                val headers = splitRow(trimmed)
                i += 2
                sb.append("<table><thead><tr>")
                headers.forEach { sb.append("<th>${formatInline(it)}</th>") }
                sb.append("</tr></thead><tbody>")
                while (i < lines.size && lines[i].contains("|") && lines[i].trim().isNotEmpty()) {
                    sb.append("<tr>")
                    splitRow(lines[i]).forEach { sb.append("<td>${formatInline(it)}</td>") }
                    sb.append("</tr>")
                    i++
                }
                sb.append("</tbody></table>")
                continue
            }

            if (trimmed.startsWith("- ") || trimmed.startsWith("* ")) {
                sb.append("<ul>")
                while (i < lines.size && (lines[i].trim().startsWith("- ") || lines[i].trim().startsWith("* "))) {
                    sb.append("<li>${formatInline(lines[i].trim().substring(2))}</li>")
                    i++
                }
                sb.append("</ul>")
                continue
            }

            if (Regex("^\\d+\\.\\s+.*").matches(trimmed)) {
                sb.append("<ol>")
                while (i < lines.size && Regex("^\\d+\\.\\s+.*").matches(lines[i].trim())) {
                    val itemText = lines[i].trim().replaceFirst(Regex("^\\d+\\.\\s+"), "")
                    sb.append("<li>${formatInline(itemText)}</li>")
                    i++
                }
                sb.append("</ol>")
                continue
            }

            when {
                trimmed.startsWith("#### ") -> sb.append("<h4>${formatInline(trimmed.substring(5))}</h4>")
                trimmed.startsWith("### ") -> sb.append("<h3>${formatInline(trimmed.substring(4))}</h3>")
                trimmed.startsWith("## ") -> sb.append("<h2>${formatInline(trimmed.substring(3))}</h2>")
                trimmed.startsWith("# ") -> sb.append("<h1>${formatInline(trimmed.substring(2))}</h1>")
                trimmed.isEmpty() -> sb.append("<br/>")
                else -> sb.append("<p style='margin:4px 0;'>${formatInline(line)}</p>")
            }
            i++
        }
        return sb.toString()
    }

    private fun formatInline(raw: String): String {
        var out = escapeHtml(raw)
        out = out.replace(Regex("`([^`]+)`"), "<code>$1</code>")
        out = out.replace(Regex("\\*\\*([^*]+)\\*\\*"), "<strong>$1</strong>")
        out = out.replace(Regex("\\*([^*]+)\\*"), "<em>$1</em>")
        return out
    }
}
