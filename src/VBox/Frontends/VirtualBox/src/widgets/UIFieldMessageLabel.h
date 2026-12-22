/* $Id$ */
/** @file
 * VBox Qt GUI - UIFieldMessageLabel class declaration.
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

#ifndef FEQT_INCLUDED_SRC_widgets_UIFieldMessageLabel_h
#define FEQT_INCLUDED_SRC_widgets_UIFieldMessageLabel_h
#ifndef RT_WITHOUT_PRAGMA_ONCE
# pragma once
#endif

/* Qt includes: */
#include <QLabel>

/* GUI includes: */
#include "UILibraryDefs.h"

/** QLabel extension showing a validation message under the field it is about.
  * Hidden while there is no message, word-wrapped, a little smaller than
  * the field text and coloured to stand out in both light and dark themes. */
class SHARED_LIBRARY_STUFF UIFieldMessageLabel : public QLabel
{
public:

    /** Constructs field message label passing @a pParent to the base-class. */
    UIFieldMessageLabel(QWidget *pParent = 0);

    /** Defines the @a strMessage to show, an empty one hides the label. */
    void setMessage(const QString &strMessage);

protected:

    /** Handles any Qt @a pEvent change, palette changes in particular. */
    virtual void changeEvent(QEvent *pEvent) RT_OVERRIDE;

private:

    /** Updates text colour for the current palette. */
    void updateColor();

    /** Holds whether the colour is being updated, to ignore the palette change this causes. */
    bool  m_fUpdatingColor;
};

#endif /* !FEQT_INCLUDED_SRC_widgets_UIFieldMessageLabel_h */
