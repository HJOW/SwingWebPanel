package org.duckdns.hjow.swingwebpanel.credential;

import java.awt.Window;
import java.beans.PropertyChangeEvent;
import java.beans.PropertyChangeListener;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import org.duckdns.hjow.swingwebpanel.CredentialRequest;

/** Standard Swing interface for account storage and sharing decisions. / 계정 저장 또는 공유 결정을 받는 기본 Swing 화면. */
public final class SwingCredentialConsent {
    /** Prevents instantiation of the stateless presenter. / 상태가 없는 표시 객체의 인스턴스화를 방지한다. */
    private SwingCredentialConsent() {
    }

    /** Opens the credential consent prompt on the EDT. / EDT에서 자격 증명 동의 창을 연다. */
    public static void show(Window owner, final CredentialRequest request) {
        if (owner == null || !owner.isShowing() || request.getChoices().isEmpty()) {
            request.reject();
            return;
        }
        final JComboBox choices = new JComboBox();
        for (String name : request.getChoices()) { // 사이트가 전달한 텍스트가 HTML로 해석되지 않도록 계정 레이블을 붙인다.
            choices.addItem("Account: " + name);
        }
        choices.getAccessibleContext().setAccessibleName("Account");
        choices.setSelectedIndex(0);
        String action = request.isStoring() ? "Save" : "Share";
        Object account = request.isStoring() ? choices.getSelectedItem() : choices;
        String question = request.isStoring() ? "Save the account for " : "Share an account with ";
        final JOptionPane pane = new JOptionPane(new Object[] { question + request.getOrigin(), account },
                JOptionPane.QUESTION_MESSAGE, JOptionPane.OK_CANCEL_OPTION, null, new Object[] { "Cancel", action }, "Cancel");
        final JDialog dialog = pane.createDialog(owner, request.isStoring() ? "Save credential" : "Choose credential");
        dialog.setModal(false);
        final String approved = action;
        pane.addPropertyChangeListener(JOptionPane.VALUE_PROPERTY, new PropertyChangeListener() {
            /** Completes the request from Swing's chosen response. / Swing에서 선택한 응답으로 요청을 완료한다. */
            public void propertyChange(PropertyChangeEvent event) {
                Object value = event.getNewValue();
                if (value == JOptionPane.UNINITIALIZED_VALUE) {
                    return;
                }
                dialog.dispose();
                if (approved.equals(value) && choices.getSelectedIndex() >= 0) {
                    request.approve(choices.getSelectedIndex());
                } else {
                    request.reject();
                }
            }
        });
        request.onCancel(new Runnable() {
            /** Schedules dismissal when navigation cancels the request. / 탐색이 요청을 취소하면 창 닫기를 예약한다. */
            public void run() {
                SwingUtilities.invokeLater(new Runnable() {
                    /** Disposes the nonmodal dialog on the EDT. / EDT에서 비모달 대화 상자를 닫는다. */
                    public void run() {
                        dialog.dispose();
                    }
                });
            }
        });
        if (request.isPending()) {
            dialog.setVisible(true);
        } else {
            dialog.dispose();
        }
    }
}
