package com.client.xray.clinic.views.components;

import com.client.xray.clinic.models.Patient;
import com.client.xray.clinic.utils.AgeFormat;
import com.client.xray.clinic.utils.Colors;
import javax.swing.*;
import java.awt.*;

public class PatientCardRenderer extends JPanel implements ListCellRenderer<Patient> {
    private JLabel lblName, lblAge, lblFather, lblNumber;
    private RoundedPanel cardPanel;
    
    public PatientCardRenderer() {
        setLayout(new BorderLayout(5, 5));
        setOpaque(false);
        setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 8));
        setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        
        cardPanel = new RoundedPanel();
        cardPanel.setShowShadow(false);
        cardPanel.setRadius(10);
        cardPanel.setLayout(new BorderLayout(10, 0));
        cardPanel.setBorder(BorderFactory.createEmptyBorder(10, 15, 10, 15));
        
        JPanel infoPanel = new JPanel();
        infoPanel.setLayout(new BoxLayout(infoPanel, BoxLayout.Y_AXIS));
        infoPanel.setOpaque(false);
        
        lblName = new JLabel();
        lblName.setFont(new Font("Segoe UI", Font.BOLD, 14));
        lblName.setForeground(Colors.TEXT_PRIMARY);
        lblName.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);

        // رقم المريض في لصيقة مستقلة إلى يسار الاسم لا داخل نصّه: خلط الرقم
        // اللاتيني بالاسم العربي في لصيقة واحدة يترك ترتيبه لخوارزمية bidi،
        // فيقفز موقعه حسب ما يسبقه ويليه.
        JPanel namePanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        namePanel.setOpaque(false);
        namePanel.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        lblNumber = new JLabel();
        lblNumber.setFont(new Font("Segoe UI", Font.BOLD, 12));
        lblNumber.setForeground(Colors.PRIMARY);
        namePanel.add(lblName);
        namePanel.add(lblNumber);
        
        // سطر مستقل لكل تفصيل: العمر صار يُعرض بالسنوات والأشهر والأيام، ولا يتسع
        // له سطر واحد مع اسم الأب في لوحة عرضها 280 بكسل — كان سيُقصّ.
        JPanel fatherPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 5, 0));
        fatherPanel.setOpaque(false);
        fatherPanel.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        lblFather = new JLabel();
        lblFather.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        lblFather.setForeground(Colors.TEXT_SECONDARY);
        fatherPanel.add(lblFather);

        JPanel agePanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 5, 0));
        agePanel.setOpaque(false);
        agePanel.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        lblAge = new JLabel();
        lblAge.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        lblAge.setForeground(Colors.TEXT_SECONDARY);
        agePanel.add(lblAge);

        infoPanel.add(namePanel);
        infoPanel.add(Box.createVerticalStrut(4));
        infoPanel.add(fatherPanel);
        infoPanel.add(agePanel);
        
        cardPanel.add(infoPanel, BorderLayout.CENTER);
        
        add(cardPanel, BorderLayout.CENTER);
    }
    
    @Override
    public Component getListCellRendererComponent(
            JList<? extends Patient> list, Patient patient, 
            int index, boolean isSelected, boolean cellHasFocus) {
        
        lblName.setText(patient.getPatientName());

        String patientNumber = patient.getPatientNumber();
        lblNumber.setText(patientNumber == null || patientNumber.trim().isEmpty()
            ? "" : "#" + patientNumber.trim());
        
        String fatherName = patient.getFatherName();
        if (fatherName != null && !fatherName.trim().isEmpty()) {
            lblFather.setText("\u0627\u0644\u0623\u0628: " + fatherName.trim());
        } else {
            lblFather.setText("");
        }
        
        // \u0628\u0627\u0644\u0633\u0646\u0648\u0627\u062a \u0648\u0627\u0644\u0623\u0634\u0647\u0631 \u0648\u0627\u0644\u0623\u064a\u0627\u0645: \u0639\u0645\u0631 \u0627\u0644\u0631\u0636\u064a\u0639 \u0628\u0627\u0644\u0633\u0646\u0648\u0627\u062a \u0648\u062d\u062f\u0647\u0627 \u064a\u0638\u0647\u0631 \u00ab0 \u0633\u0646\u0629\u00bb\u060c
        // \u0648\u0647\u0648 \u0641\u0627\u0631\u0642 \u0645\u0647\u0645 \u0641\u064a \u0639\u064a\u0627\u062f\u0629 \u0623\u0634\u0639\u0629.
        String age = AgeFormat.describe(patient.getBirthDate());
        lblAge.setText(age.isEmpty() ? "" : "\u0627\u0644\u0639\u0645\u0631: " + age);
        
        if (isSelected) {
            cardPanel.setColors(Colors.SELECTED_BG, Colors.PRIMARY);
            lblName.setForeground(new Color(13, 71, 161));
        } else {
            cardPanel.setColors(Colors.CARD_BG, Colors.BORDER);
            lblName.setForeground(Colors.TEXT_PRIMARY);
        }
        
        setBackground(list.getBackground());
        return this;
    }
}
