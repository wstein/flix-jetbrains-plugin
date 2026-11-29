package org.flixlang.intellij.lang.parser

import com.intellij.lang.PsiBuilder
import com.intellij.lang.parser.GeneratedParserUtilBase
import com.intellij.psi.TokenType
import com.intellij.psi.tree.IElementType
import org.flixlang.intellij.lang.psi.FlixTypes

/**
 * Grammar-Kit `parserUtilClass`: FlixParser.java resolves both the generated code's own inherited
 * helpers (recursion_guard_, consumeToken, report_error_, ...) and this object's own methods via a
 * single `import static ...FlixParserUtil.*`, since Java's static import follows the class
 * hierarchy -- extending [GeneratedParserUtilBase] here is what keeps every existing generated call
 * working exactly as it did with the implicit default. `@JvmStatic` is required on every member
 * referenced from an `<<external>>` rule in Flix.bnf: Grammar-Kit calls them as plain static Java
 * methods (`FlixParserUtil.methodName(builder_, level_)`), not through Kotlin's `INSTANCE` field.
 *
 * [consumeUntilTraitMemberStart] mirrors Parser2.scala's own hand-written trait-body recovery loop
 * (`while (!nth(0).isFirstInTraitDecl && !eat(TokenKind.CurlyR) && !eof()) { advance() }`): skip
 * tokens one at a time until either a token that can start a new trait member is reached (left
 * unconsumed, for the *next* traitMember attempt to pick up) or CURLY_R is reached (consumed, since
 * that's the trait body's own closing brace). This is the one thing a declarative Grammar-Kit rule
 * can't express: "consume any token, of whichever kind, repeatedly" has no built-in wildcard, and
 * enumerating the ~150 non-trait-member-start tokens by hand would be both unwieldy and silently
 * wrong the moment a new token is added elsewhere in the grammar.
 *
 * [isBlockNotRecord] mirrors Parser2.isBlockExpr() exactly: a `{` opens a block, a record literal,
 * or a record operation, and the reference disambiguates with a fixed 2-token lookahead rather
 * than trying one shape and backtracking to the other -- `{ }` / `{ x = ... }` / `{ +x ... }` /
 * `{ -x ... }` are a record shape, everything else is a block. A prior attempt at this same
 * fixture pinned `block` directly (reverted, see Flix.bnf's own comment above `blockOrRecordExpr`
 * for the full account): once pinned, `block` could never fail and backtrack to let
 * `recordOperationExpr` try, breaking every real record literal whose leading field name also
 * happens to parse as a complete (if incomplete-looking) statement on its own. Resolving the
 * ambiguity *before* choosing, the same way the reference does, is what makes pinning `block`
 * safe: once this predicate says "block", `recordOperationExpr` is never reached anyway, so there
 * is nothing left needing `block` to backtrack.
 */
object FlixParserUtil : GeneratedParserUtilBase() {

    private val PACKAGE_TARGET_START: Set<IElementType> = setOf(
        FlixTypes.NAME_LOWERCASE, FlixTypes.NAME_UPPERCASE, FlixTypes.NAME_MATH,
        FlixTypes.UNDERSCORE, FlixTypes.GENERIC_OPERATOR, FlixTypes.STATIC_UPPER_KW,
        FlixTypes.CURLY_L,
    )

    /**
     * Parser2 accepts a spaced package separator so the `use` tree survives, but reports it as
     * malformed when a package path follows. A dangling separator at the end of a line is left
     * to ordinary recovery, matching the reference's lookahead distinction.
     */
    @JvmStatic
    fun consumePackageColonColon(builder: PsiBuilder, level: Int): Boolean {
        if (builder.tokenType != FlixTypes.COLON_COLON) return false
        if (builder.lookAhead(1) in PACKAGE_TARGET_START) {
            builder.error("Write package separator :: without whitespace on either side")
        }
        builder.advanceLexer()
        return true
    }

    /** Parser2 keeps a match scrutinee when no body follows; leave the next declaration intact. */
    @JvmStatic
    fun missingMatchBody(builder: PsiBuilder, level: Int): Boolean {
        if (builder.tokenType == FlixTypes.CURLY_L) return false
        builder.error("Expected match body")
        return true
    }

    @JvmStatic
    fun illegalEnum(builder: PsiBuilder, level: Int): Boolean {
        builder.error("An enum shorthand cannot also have a case body")
        return true
    }

    @JvmStatic
    fun illegalOperationTypeParameters(builder: PsiBuilder, level: Int, body: Parser): Boolean {
        val marker = builder.mark()
        if (!body.parse(builder, level + 1)) {
            marker.rollbackTo()
            return false
        }
        marker.error("Effect operations cannot have type parameters")
        return true
    }

    @JvmStatic
    fun illegalOperationEffect(builder: PsiBuilder, level: Int, body: Parser): Boolean {
        val marker = builder.mark()
        if (!body.parse(builder, level + 1)) {
            marker.rollbackTo()
            return false
        }
        marker.error("Effect operations cannot have an effect annotation")
        return true
    }

    @JvmStatic
    fun missingBinaryOperator(builder: PsiBuilder, level: Int): Boolean {
        val trivia = setOf(TokenType.WHITE_SPACE, FlixTypes.COMMENT_LINE, FlixTypes.COMMENT_DOC, FlixTypes.COMMENT_BLOCK)
        var relative = -1
        while (builder.rawLookup(relative) in trivia) relative--
        val start = builder.rawTokenTypeStart(relative + 1).coerceAtLeast(0)
        val gap = builder.originalText.subSequence(start, builder.currentOffset)
        val newLine = gap.any { it == '\n' || it == '\r' }
        builder.error(if (newLine) "Expected semicolon" else "Expected binary operator")
        return true
    }

    private val TRAIT_MEMBER_START: Set<IElementType> = setOf(
        FlixTypes.DEF_KW, FlixTypes.TYPE_KW,
        FlixTypes.PUB_KW, FlixTypes.SEALED_KW, FlixTypes.MUT_KW,
        FlixTypes.ANNOTATION, FlixTypes.COMMENT_DOC,
    )

    @JvmStatic
    fun consumeUntilTraitMemberStart(builder: PsiBuilder, level: Int): Boolean {
        // Parser2.scala's own recovery loop is only ever entered from the `case at =>` branch of
        // an outer `nth(0) match` that has *already* ruled out `CurlyR` via its own separate
        // `case CurlyR => continue = false` branch -- so by the time that loop's inner
        // `!eat(CurlyR)` check can fire, at least one non-CurlyR token has necessarily been
        // skipped already. This flat external rule collapses both checks into one function, so it
        // needs the same guard explicitly: if CURLY_R is the very *first* token seen, with nothing
        // skipped yet, that's the trait body's own clean, legitimate close (e.g. right after a
        // well-formed last member) -- return false and leave it untouched for traitBody's own
        // trailing CURLY_R to consume normally. Only once something else has already been skipped
        // does reaching CURLY_R mean "this is where the garbage run ends", at which point it's
        // consumed as part of that run, matching Parser2.scala exactly.
        if (builder.tokenType == FlixTypes.CURLY_R) return false
        var consumedAny = false
        while (true) {
            val tokenType = builder.tokenType ?: break
            if (tokenType in TRAIT_MEMBER_START) break
            if (tokenType == FlixTypes.CURLY_R) {
                builder.advanceLexer()
                consumedAny = true
                break
            }
            builder.advanceLexer()
            consumedAny = true
        }
        return consumedAny
    }

    @JvmStatic
    fun isBlockNotRecord(builder: PsiBuilder, level: Int): Boolean {
        val next1 = builder.lookAhead(1)
        val next2 = builder.lookAhead(2)
        val isRecordShape = next1 == FlixTypes.CURLY_R ||
            (next1 == FlixTypes.NAME_LOWERCASE && next2 == FlixTypes.EQUAL) ||
            (next1 == FlixTypes.PLUS && next2 == FlixTypes.NAME_LOWERCASE) ||
            (next1 == FlixTypes.MINUS && next2 == FlixTypes.NAME_LOWERCASE)
        return !isRecordShape
    }
}
