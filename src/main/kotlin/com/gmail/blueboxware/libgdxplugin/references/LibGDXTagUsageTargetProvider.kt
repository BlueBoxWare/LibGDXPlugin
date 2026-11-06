package com.gmail.blueboxware.libgdxplugin.references

import com.gmail.blueboxware.libgdxplugin.utils.*
import com.intellij.find.findUsages.DefaultUsageTargetProvider
import com.intellij.find.findUsages.PsiElement2UsageTargetAdapter
import com.intellij.openapi.editor.Editor
import com.intellij.psi.*
import com.intellij.usages.UsageTarget
import org.jetbrains.kotlin.analysis.api.permissions.KaAllowAnalysisOnEdt
import org.jetbrains.kotlin.analysis.api.permissions.allowAnalysisOnEdt
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtStringTemplateExpression


/*
 * Copyright 2018 Blue Box Ware
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
@Suppress("CanBeDumbAware")
internal class LibGDXTagUsageTargetProvider : DefaultUsageTargetProvider() {

    override fun getTargets(editor: Editor, file: PsiFile): Array<UsageTarget>? {

        if (!file.project.isLibGDXProject()) {
            return UsageTarget.EMPTY_ARRAY
        }

        file.findElementAt(editor.caretModel.offset)?.let { sourceElement ->

            if (sourceElement.isLeaf(JavaTokenType.STRING_LITERAL)) {

                if (
                    sourceElement.getParentOfType<PsiAnnotation>()?.qualifiedName == TAG_ANNOTATION_NAME
                    || (sourceElement.parent.parent is PsiExpressionList
                            && sourceElement.getParentOfType<PsiMethodCallExpression>()?.isColorsPutCall() == true
                            )
                ) {

                    sourceElement.getParentOfType<PsiLiteralExpression>()?.let {
                        return arrayOf(PsiElement2UsageTargetAdapter(it, false))
                    }

                }

            } else if (sourceElement.isLeaf(
                    KtTokens.REGULAR_STRING_PART,
                    KtTokens.CLOSING_QUOTE,
                    KtTokens.OPEN_QUOTE
                )
            ) {

                @OptIn(KaAllowAnalysisOnEdt::class)
                if (
                    allowAnalysisOnEdt {
                        sourceElement
                            .getParentOfType<KtStringTemplateExpression>()
                            ?.isInAnnotation(TAG_ANNOTATION_NAME)
                    } == true
                    || sourceElement
                        .getParentOfType<KtCallExpression>()
                        ?.isColorsPutCall() == true
                ) {

                    sourceElement.getParentOfType<KtStringTemplateExpression>()?.let {
                        return arrayOf(PsiElement2UsageTargetAdapter(it, false))
                    }

                }

            }

        }

        return UsageTarget.EMPTY_ARRAY
    }

    override fun getTargets(psiElement: PsiElement): Array<UsageTarget>? {
        return null
    }

}
