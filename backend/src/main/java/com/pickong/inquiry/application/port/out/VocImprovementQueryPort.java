package com.pickong.inquiry.application.port.out;

import com.pickong.inquiry.application.dto.VocImprovementView;
import java.util.List;

public interface VocImprovementQueryPort {
    List<VocImprovementView> list();
}
