package com.pirasalbe.lint

import com.android.tools.lint.client.api.UElementHandler
import com.android.tools.lint.detector.api.Category
import com.android.tools.lint.detector.api.Detector
import com.android.tools.lint.detector.api.Implementation
import com.android.tools.lint.detector.api.Issue
import com.android.tools.lint.detector.api.JavaContext
import com.android.tools.lint.detector.api.Scope
import com.android.tools.lint.detector.api.Severity
import com.android.tools.lint.detector.api.SourceCodeScanner
import org.jetbrains.uast.UBinaryExpression
import org.jetbrains.uast.UBlockExpression
import org.jetbrains.uast.UCallExpression
import org.jetbrains.uast.UElement
import org.jetbrains.uast.UExpression
import org.jetbrains.uast.UIfExpression
import org.jetbrains.uast.ULiteralExpression
import org.jetbrains.uast.UPolyadicExpression
import org.jetbrains.uast.UReferenceExpression
import org.jetbrains.uast.USwitchClauseExpressionWithBody
import org.jetbrains.uast.USwitchExpression
import org.jetbrains.uast.UastBinaryOperator
import org.jetbrains.uast.UastCallKind

/**
 * Flags user-visible text that is written as a literal in Kotlin instead of coming from
 * `res/values/strings.xml`. It understands literals, templates/concatenations, if-expressions,
 * UI builder calls, text/contentDescription/hint assignments and their setters, including
 * literals nested in `when` branches and blocks. Lint's own `HardcodedText` only sees XML layouts, and this app builds
 * its whole UI in code, so this covers the programmatic side.
 */
class HardcodedUiStringDetector : Detector(), SourceCodeScanner {
    override fun getApplicableUastTypes(): List<Class<out UElement>> = listOf(UCallExpression::class.java, UBinaryExpression::class.java)

    override fun createUastHandler(context: JavaContext): UElementHandler =
        object : UElementHandler() {
            override fun visitCallExpression(node: UCallExpression) {
                val index =
                    if (node.kind == UastCallKind.CONSTRUCTOR_CALL) {
                        CONSTRUCTOR_SINKS[node.classReference?.resolvedName] ?: return
                    } else {
                        TEXT_SINKS[node.methodName] ?: SETTER_SINKS[node.methodName] ?: return
                    }
                node.valueArguments.getOrNull(index)?.let { reportIfLiteral(context, it, node) }
            }

            override fun visitBinaryExpression(node: UBinaryExpression) {
                if (node.operator != UastBinaryOperator.ASSIGN) return
                val name = (node.leftOperand as? UReferenceExpression)?.resolvedName ?: return
                if (name !in TEXT_PROPERTIES) return
                reportIfLiteral(context, node.rightOperand, node)
            }
        }

    /** True for a literal, a string template or a concatenation that contains literal text. */
    private fun isHardcodedText(expression: UExpression): Boolean =
        when (expression) {
            is ULiteralExpression -> (expression.value as? String)?.isNotBlank() == true
            is UPolyadicExpression -> expression.operands.any { isHardcodedText(it) }
            is UIfExpression ->
                listOfNotNull(expression.thenExpression, expression.elseExpression).any { isHardcodedText(it) }
            is USwitchExpression -> expression.body.expressions.any { isHardcodedText(it) }
            is USwitchClauseExpressionWithBody -> expression.body.expressions.any { isHardcodedText(it) }
            is UBlockExpression -> expression.expressions.any { isHardcodedText(it) }
            else -> false
        }

    private fun reportIfLiteral(
        context: JavaContext,
        expression: UExpression,
        node: UElement,
    ) {
        if (!isHardcodedText(expression)) return
        context.report(
            ISSUE,
            node,
            context.getLocation(expression),
            "Hard-coded UI text: move it to res/values/strings.xml so it can be translated",
        )
    }

    companion object {
        /** UI builders whose [Map] value is the index of the text argument. */
        private val TEXT_SINKS =
            mapOf(
                "body" to 0,
                "title" to 0,
                "label" to 0,
                "toggleButton" to 0,
                "switchRow" to 0,
                "weatherKeySection" to 0,
                "codeBlock" to 1,
                "dropdownField" to 1,
                "makeText" to 1,
                "promptProfileName" to 0,
                "setTitle" to 0,
                "setMessage" to 0,
                "setPositiveButton" to 0,
                "setNegativeButton" to 0,
                "setNeutralButton" to 0,
            )

        /** Property setters that Kotlin may lower to plain calls. */
        private val SETTER_SINKS =
            mapOf(
                "setText" to 0,
                "setContentDescription" to 0,
                "setHint" to 0,
            )

        /** Constructors whose [Map] value is the index of the text argument. */
        private val CONSTRUCTOR_SINKS = mapOf("SliderRow" to 1)

        /** Properties that end up on screen. */
        private val TEXT_PROPERTIES = setOf("text", "contentDescription", "hint")

        val ISSUE: Issue =
            Issue.create(
                id = "HardcodedUiString",
                briefDescription = "Hard-coded text in a UI builder",
                explanation =
                    "User-visible text must come from res/values/strings.xml so it can be " +
                        "translated.",
                category = Category.CORRECTNESS,
                priority = 6,
                severity = Severity.WARNING,
                implementation = Implementation(HardcodedUiStringDetector::class.java, Scope.JAVA_FILE_SCOPE),
            )
    }
}
