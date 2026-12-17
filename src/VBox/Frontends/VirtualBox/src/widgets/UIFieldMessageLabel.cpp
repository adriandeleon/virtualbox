/* $Id$ */
/** @file
 * VBox Qt GUI - UIFieldMessageLabel class implementation.
 */

/*
 * Copyright (C) 2026 Oracle and/or its affiliates.
 *
 * This file is part of VirtualBox base platform packages, as
 * available from https://www.virtualbox.org.
 *
 * This program is free software; you can redistribute it and/or
 * modify it under the terms of the GNU General Public License
 * as published by the Free Software Foundation, in version 3 of the
 * License.
 *
 * This program is distributed in the hope that it will be useful, but
 * WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the GNU
 * General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program; if not, see <https://www.gnu.org/licenses>.
 *
 * SPDX-License-Identifier: GPL-3.0-only
 */

/* Qt includes: */
#include <QApplication>
#include <QEvent>

/* GUI includes: */
#include "UIFieldMessageLabel.h"


UIFieldMessageLabel::UIFieldMessageLabel(QWidget *pParent /* = 0 */)
    : QLabel(pParent)
    , m_fUpdatingColor(false)
{
    setWordWrap(true);
    setTextFormat(Qt::RichText);
    setSizePolicy(QSizePolicy::Preferred, QSizePolicy::Minimum);
    QFont fnt = font();
    if (fnt.pointSizeF() > 0)
        fnt.setPointSizeF(fnt.pointSizeF() * .92);
    setFont(fnt);
    updateColor();
    hide();
}

void UIFieldMessageLabel::setMessage(const QString &strMessage)
{
    if (text() != strMessage)
        setText(strMessage);
    setVisible(!strMessage.isEmpty());
}

void UIFieldMessageLabel::changeEvent(QEvent *pEvent)
{
    QLabel::changeEvent(pEvent);
    if (   !m_fUpdatingColor
        && (pEvent->type() == QEvent::PaletteChange || pEvent->type() == QEvent::StyleChange))
        updateColor();
}

void UIFieldMessageLabel::updateColor()
{
    m_fUpdatingColor = true;
    /* Dark orange on light backgrounds, light orange on dark ones, judged by the window colour: */
    QPalette pal = QApplication::palette(this);
    const bool fDark = pal.color(QPalette::Window).lightness() < 128;
    const QColor color = fDark ? QColor(0xF4, 0xA2, 0x6B) : QColor(0xB0, 0x3A, 0x0A);
    pal.setColor(QPalette::Active, QPalette::WindowText, color);
    pal.setColor(QPalette::Inactive, QPalette::WindowText, color);
    setPalette(pal);
    m_fUpdatingColor = false;
}
