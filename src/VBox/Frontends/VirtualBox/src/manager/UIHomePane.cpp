/* $Id: UIHomePane.cpp 112403 2026-01-11 19:29:08Z knut.osmundsen@oracle.com $ */
/** @file
 * VBox Qt GUI - UIHomePane class implementation.
 */

/*
 * Copyright (C) 2010-2026 Oracle and/or its affiliates.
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
#include <QButtonGroup>
#include <QGridLayout>
#include <QLabel>
#include <QPushButton>
#include <QStyle>

/* GUI includes */
#include "UICommon.h"
#include "UIDesktopWidgetWatchdog.h"
#include "UIExtraDataManager.h"
#include "UIIconPool.h"
#include "UITranslationEventListener.h"
#include "UIHomePane.h"

/* Other VBox includes: */
#include "iprt/assert.h"


/*********************************************************************************************************************************
*   Class UIHomePane implementation.                                                                                             *
*********************************************************************************************************************************/

UIHomePane::UIHomePane(QWidget *pParent /* = 0 */)
    : QWidget(pParent)
    , m_pLabelGreetings(0)
    , m_pButtonCreate(0)
    , m_pLabelTasks(0)
    , m_pLabelMode(0)
    , m_pLabelIcon(0)
{
    prepare();
}

bool UIHomePane::event(QEvent *pEvent)
{
    /* Handle known event types: */
    switch (pEvent->type())
    {
        case QEvent::Show:
        case QEvent::ScreenChangeInternal:
        {
            /* Update stuff: */
            updatePixmap();
            break;
        }
        default:
            break;
    }

    /* Call to base-class: */
    return QWidget::event(pEvent);
}

void UIHomePane::sltRetranslateUI()
{
    /* Translate greetings text: */
    if (m_pLabelGreetings)
        m_pLabelGreetings->setText(tr("<h3>Get started with VirtualBox</h3>"
                                      "<p>A virtual machine (VM) runs another operating system in a window on this computer. "
                                      "Pick an installer ISO and VirtualBox suggests memory, processors and disk size for it. "
                                      "You can change everything later.</p>"));

    /* Translate the primary first step: */
    if (m_pButtonCreate)
        m_pButtonCreate->setText(tr("&New Virtual Machine..."));

    /* Translate the other first steps: */
    if (m_pLabelTasks)
        m_pLabelTasks->setText(tr("<p>Or <a href=#open#>add an existing VM</a>, "
                                  "<a href=#import#>import an appliance</a> "
                                  "or <a href=#configure#>set up preferences</a>.</p>"
                                  "<p>Press %1 for help, or read the "
                                  "<a href=https://docs.oracle.com/en/virtualization/virtualbox/index.html>"
                                  "VirtualBox documentation</a> and "
                                  "<a href=https://www.virtualbox.org>virtualbox.org</a>.</p>")
                                  .arg(QKeySequence(QKeySequence::HelpContents).toString(QKeySequence::NativeText)));

    /* Translate experience mode stuff: */
    if (m_pLabelMode)
        m_pLabelMode->setText(tr("<p><b>How much should VirtualBox show?</b> "
                                 "Basic mode hides advanced options, tools and wizards. Expert mode shows everything. "
                                 "You can switch any time in Preferences or in a VM's Settings.</p>"));
    if (m_buttons.contains(false))
        m_buttons.value(false)->setText(tr("Basic Mode"));
    if (m_buttons.contains(true))
        m_buttons.value(true)->setText(tr("Expert Mode"));
}

void UIHomePane::sltHandleLinkActivated(const QString &strLink)
{
    /* Compose a list of tasks mentioned in the sltRetranslateUI(): */
    QMap<QString, HomeTask> tasks;
    tasks["#configure#"] = HomeTask_Configure;
    tasks["#create#"]    = HomeTask_Create;
    tasks["#open#"]      = HomeTask_Open;
    tasks["#import#"]    = HomeTask_Import;
    tasks["#export#"]    = HomeTask_Export;

    /* Handle known tasks first of all: */
    if (tasks.contains(strLink))
        emit sigHomeTask(tasks.value(strLink));
    /* Otherwise throw it to a browser: */
    else
        uiCommon().openURL(strLink);
}

void UIHomePane::sltHandleCreateClicked()
{
    emit sigHomeTask(HomeTask_Create);
}

void UIHomePane::sltHandleButtonClicked(QAbstractButton *pButton)
{
    /* Make sure one of buttons was really pressed: */
    AssertReturnVoid(m_buttons.contains(pButton));

    /* Hide everything related to experience mode: */
    if (m_pLabelMode)
        m_pLabelMode->hide();
    if (m_buttons.contains(false))
        m_buttons.value(false)->hide();
    if (m_buttons.contains(true))
        m_buttons.value(true)->hide();

    /* Check which button was pressed actually and save the value: */
    const bool fExpertMode = m_buttons.key(pButton, false);
    gEDataManager->setSettingsInExpertMode(fExpertMode);
}

void UIHomePane::prepare()
{
    /* Prepare default welcome icon: */
    m_icon = UIIconPool::iconSet(":/tools_banner_global_200px.png");

    /* Prepare main layout: */
    QGridLayout *pMainLayout = new QGridLayout(this);
    if (pMainLayout)
    {
        const int iL = qApp->style()->pixelMetric(QStyle::PM_LayoutLeftMargin) / 2;
        const int iT = qApp->style()->pixelMetric(QStyle::PM_LayoutTopMargin);
        const int iR = qApp->style()->pixelMetric(QStyle::PM_LayoutRightMargin);
        const int iB = qApp->style()->pixelMetric(QStyle::PM_LayoutBottomMargin) / 2;
#ifdef VBOX_WS_MAC
        const int iSpacing = 20;
#else
        const int iSpacing = qApp->style()->pixelMetric(QStyle::PM_LayoutVerticalSpacing);
#endif
        pMainLayout->setContentsMargins(iL, iT, iR, iB);
        pMainLayout->setSpacing(iSpacing);

        /* Prepare the left column holding the text and the actions: */
        QVBoxLayout *pLayoutText = new QVBoxLayout;
        if (pLayoutText)
        {
            pLayoutText->setSpacing(iSpacing);

            /* Prepare greetings label: */
            m_pLabelGreetings = createTextLabel();
            if (m_pLabelGreetings)
                pLayoutText->addWidget(m_pLabelGreetings);

            /* Prepare the primary first step, creating a VM: */
            m_pButtonCreate = new QPushButton(this);
            if (m_pButtonCreate)
            {
                m_pButtonCreate->setIcon(UIIconPool::iconSet(":/vm_new_32px.png"));
                m_pButtonCreate->setIconSize(QSize(24, 24));
                m_pButtonCreate->setDefault(true);
                connect(m_pButtonCreate, &QPushButton::clicked, this, &UIHomePane::sltHandleCreateClicked);
                pLayoutText->addWidget(m_pButtonCreate, 0, Qt::AlignLeft);
            }

            /* Prepare the label with the other first steps: */
            m_pLabelTasks = createTextLabel();
            if (m_pLabelTasks)
            {
                m_pLabelTasks->setTextInteractionFlags(Qt::LinksAccessibleByMouse | Qt::LinksAccessibleByKeyboard);
                connect(m_pLabelTasks, &QLabel::linkActivated, this, &UIHomePane::sltHandleLinkActivated);
                pLayoutText->addWidget(m_pLabelTasks);
            }

            /* This block for the case if experienced mode is NOT defined yet: */
            if (gEDataManager->extraDataString(UIExtraDataDefs::GUI_Settings_ExpertMode).isNull())
            {
                /* Prepare experience mode label: */
                m_pLabelMode = createTextLabel();
                if (m_pLabelMode)
                {
                    pLayoutText->addSpacing(iSpacing);
                    pLayoutText->addWidget(m_pLabelMode);
                }

                /* Prepare button layout: */
                QHBoxLayout *pLayoutButton = new QHBoxLayout;
                if (pLayoutButton)
                {
                    pLayoutButton->setSpacing(iSpacing / 2);

                    /* Prepare button group: */
                    QButtonGroup *pButtonGroup = new QButtonGroup(this);
                    if (pButtonGroup)
                    {
                        /* Prepare Basic button ('false' means 'not Expert'): */
                        m_buttons[false] = new QPushButton(this);
                        QAbstractButton *pButtonBasic = m_buttons.value(false);
                        if (pButtonBasic)
                        {
                            pButtonGroup->addButton(pButtonBasic);
                            pLayoutButton->addWidget(pButtonBasic);
                        }

                        /* Prepare Expert button ('true' means 'is Expert'): */
                        m_buttons[true] = new QPushButton(this);
                        QAbstractButton *pButtonExpert = m_buttons[true];
                        if (pButtonExpert)
                        {
                            pButtonGroup->addButton(pButtonExpert);
                            pLayoutButton->addWidget(pButtonExpert);
                        }

                        connect(pButtonGroup, &QButtonGroup::buttonClicked,
                                this, &UIHomePane::sltHandleButtonClicked);
                    }

                    pLayoutButton->addStretch();
                    pLayoutText->addLayout(pLayoutButton);
                }
            }

            /* Keep everything at the top: */
            pLayoutText->addStretch();
            pMainLayout->addLayout(pLayoutText, 0, 0);
        }

        /* Prepare icon label: */
        m_pLabelIcon = new QLabel(this);
        if (m_pLabelIcon)
        {
            m_pLabelIcon->setSizePolicy(QSizePolicy::Fixed, QSizePolicy::Fixed);
            pMainLayout->addWidget(m_pLabelIcon, 0, 1, Qt::AlignTop);
        }
    }

    /* Assign Help keyword: */
    uiCommon().setHelpKeyword(this, "ct_about-virtualbox" /* help keyword */);

    /* Translate finally: */
    sltRetranslateUI();
    connect(&translationEventListener(), &UITranslationEventListener::sigRetranslateUI,
            this, &UIHomePane::sltRetranslateUI);

    /* Update stuff: */
    updatePixmap();
}

void UIHomePane::updatePixmap()
{
    /* Assign corresponding icon: */
    if (!m_icon.isNull() && m_pLabelIcon)
    {
        /* Check which size goes as the default one: */
        const QList<QSize> sizes = m_icon.availableSizes();
        const QSize defaultSize = sizes.isEmpty() ? QSize(200, 200) : sizes.first();
        /* Acquire device-pixel ratio: */
        const qreal fDevicePixelRatio = gpDesktop->devicePixelRatio(this);
        m_pLabelIcon->setPixmap(m_icon.pixmap(defaultSize, fDevicePixelRatio));
    }
}

QLabel *UIHomePane::createTextLabel()
{
    QLabel *pLabel = new QLabel(this);
    pLabel->setTextFormat(Qt::RichText);
    pLabel->setWordWrap(true);
    pLabel->setSizePolicy(QSizePolicy::MinimumExpanding, QSizePolicy::Preferred);
    return pLabel;
}
