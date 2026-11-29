package org.flixlang.intellij.lang

import com.intellij.psi.PsiErrorElement
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.testFramework.ParsingTestCase
import org.flixlang.intellij.lang.psi.FlixEffectOperation

class Flix081DiagnosticsTest : ParsingTestCase("", "flix", FlixParserDefinition()) {
    override fun getTestDataPath(): String = ""
    override fun skipSpaces(): Boolean = true

    private fun errors(source: String): Int {
        val file = createPsiFile("probe", source)
        ensureParsed(file)
        return PsiTreeUtil.findChildrenOfType(file, PsiErrorElement::class.java).size
    }

    fun testIllegalEnum() {
        assertTrue(errors("enum E(Int32) { case C }") > 0)
    }

    fun testIllegalOperationTypeParameters() {
        assertTrue(errors("eff E { def op[a](x: a): a }") > 0)
    }

    fun testIllegalOperationEffectKeepsFollowingOperations() {
        val source = "eff E { def op(): Unit \\ IO def next(): Unit }"
        val file = createPsiFile("probe", source)
        ensureParsed(file)
        assertNotNull(PsiTreeUtil.findChildOfType(file, PsiErrorElement::class.java))
        val operations = PsiTreeUtil.findChildrenOfType(file, FlixEffectOperation::class.java)
        assertEquals(2, operations.size)
        assertTrue(operations.any { it.text.contains("next") })
        assertEquals(source, file.text)
    }

    fun testMissingBinaryOperator() {
        assertTrue(errors("def f(): Int32 = { 1 2 }") > 0)
    }

    fun testMissingSeparatorOnDifferentLine() {
        val file = createPsiFile("probe", "def f(): Int32 = { 1\n2 }")
        ensureParsed(file)
        val error = PsiTreeUtil.findChildOfType(file, PsiErrorElement::class.java)
        assertNotNull(error)
        assertEquals("Expected semicolon", error!!.errorDescription)
    }

    fun testMissingSeparatorAcrossCommentsAndCrLf() {
        for (source in listOf(
            "def f(): Bool = { false\n/* note */ true }",
            "def f(): Bool = { false /* note\ncontinued */ true }",
            "def f(): Bool = { false\r\n/* note */ true }",
            "def f(): Bool = { false // note\ntrue }",
        )) {
            val file = createPsiFile("probe", source)
            ensureParsed(file)
            val error = PsiTreeUtil.findChildOfType(file, PsiErrorElement::class.java)
            assertNotNull(error)
            assertEquals(source, "Expected semicolon", error!!.errorDescription)
        }
    }

    fun testMissingOperatorWithSameLineComment() {
        val file = createPsiFile("probe", "def f(): Bool = { false /* note */ true }")
        ensureParsed(file)
        val error = PsiTreeUtil.findChildOfType(file, PsiErrorElement::class.java)
        assertNotNull(error)
        assertEquals("Expected binary operator", error!!.errorDescription)
    }

    fun testValidForms() {
        assertEquals(0, errors("def f(): Int32 = { 1 + 2 }"))
        assertEquals(0, errors("enum E(Int32) with Eq"))
        assertEquals(0, errors("enum E(Int32)"))
        assertEquals(0, errors("enum E { case C }"))
        assertEquals(0, errors("eff E { def op(): Int32 -> Int32 \\ IO }"))
    }
}
