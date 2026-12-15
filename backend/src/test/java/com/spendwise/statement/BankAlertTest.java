package com.spendwise.statement;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class BankAlertTest {
    /** Made-up messages in the styles Indian banks use. */
    @ParameterizedTest
    @CsvSource(delimiter = '|', nullValues = "-", textBlock = """
            Sent Rs.250.00\\nFrom HDFC Bank A/C *1234\\nTo SWIGGY\\nOn 15/12/26\\nRef 634912345678\\nNot You?\\nCall 18002586161/SMS BLOCK UPI to 7308080808 | expense | 250.00 | Swiggy | UPI | 634912345678 | 2026-12-15
            ICICI Bank Acct XX123 debited for Rs 1,250.00 on 15-Dec-26; AMAZON PAY credited. UPI:634912345678. Call 18002662 for dispute. SMS BLOCK 123 to 9215676766. | expense | 1250.00 | Amazon Pay | UPI | 634912345678 | 2026-12-15
            Dear UPI user A/C X1234 debited by 250.0 on date 15Dec26 trf to RAMESH KUMAR Refno 634912345678. If not u? call 1800111109. -SBI | expense | 250.0 | Ramesh Kumar | UPI | 634912345678 | 2026-12-15
            INR 99.00 debited\\nA/c no. XX1234\\n15-12-26, 10:11:12\\nUPI/P2M/634912345678/ZOMATO\\nNot you? SMS BLOCKUPI Cust ID to 919951860002\\nAxis Bank | expense | 99.00 | Zomato | UPI | 634912345678 | 2026-12-15
            Sent Rs.40.00 from Kotak Bank AC X1234 to tea.stall@ybl on 15-12-26.UPI Ref 634912345678. Not you, https://kotak.com/KBANKT/Fraud | expense | 40.00 | Tea Stall | UPI | 634912345678 | 2026-12-15
            An amount of INR 300.00 has been DEBITED to your account XXX123 on 15/12/2026. Total Avail.bal INR 1,000.00. - Canara Bank | expense | 300.00 | Bank payment | Other | - | 2026-12-15
            A/c *1234 debited Rs. 75.00 on 15-12-26 to Anitha Stores. UPI:634912345678. Not you? SMS BLOCK to 9289592895 -Indian Bank | expense | 75.00 | Anitha Stores | UPI | 634912345678 | 2026-12-15
            Rs.1,299.00 spent on your SBI Credit Card ending 1234 at FLIPKART on 15/12/26. Not done by you? Call 18601801290 | expense | 1299.00 | Flipkart | Credit Card | - | 2026-12-15
            INR 500.00 spent using ICICI Bank Card XX1000 on 15-Dec-26 on BIGBASKET. Avl Limit: INR 1,00,000.00. If not you, call 1800 2662. | expense | 500.00 | Bigbasket | Credit Card | - | 2026-12-15
            Rs.5000 withdrawn from A/c XX1234 at SBI ATM on 15-12-26. Avl bal Rs.12000.50 | expense | 5000 | Cash withdrawal | Debit Card | - | 2026-12-15
            Avl Bal Rs 900.00 after Rs 100.00 debited from A/c XX1234 | expense | 100.00 | Bank payment | Other | - | -
            Rs 60.00 debited from A/c XX1234 to METRO on 15-12-26. Never share your OTP. Call 1800 2662 | expense | 60.00 | Metro | Other | - | 2026-12-15
            Credit Alert!\\nRs.500.00 credited to HDFC Bank A/c XX1234 on 15-12-26 from VPA asha.r@okaxis (UPI 634912345678) | income | 500.00 | Asha R | UPI | 634912345678 | 2026-12-15
            Dear Customer, Acct XX123 is credited with Rs 42000.00 on 15-Dec-26 from ACME TECHNOLOGIES. UPI:634912345678-ICICI Bank. | income | 42000.00 | Acme Technologies | UPI | 634912345678 | 2026-12-15
            Received Rs.500.00 in your Kotak Bank AC X1234 from asha@ybl on 15-12-26.UPI Ref:634912345678. | income | 500.00 | Asha | UPI | 634912345678 | 2026-12-15
            """)
    void readsBankMessages(String sms, String type, java.math.BigDecimal amount, String title, String method, String ref, java.time.LocalDate date) {
        BankAlert a = BankAlert.read(sms.replace("\\n", "\n"));
        assertThat(a).isNotNull();
        assertThat(a.type()).isEqualTo(type);
        assertThat(a.amount()).isEqualByComparingTo(amount);
        assertThat(a.title()).isEqualTo(title);
        assertThat(a.paymentMethod()).isEqualTo(method);
        assertThat(a.reference()).isEqualTo(ref);
        assertThat(a.date()).isEqualTo(date);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "123456 is your OTP for Rs 250.00 to be debited from A/c XX1234 at SWIGGY. Do not share it.",
            "OTP for txn of INR 500.00 on card XX1234 is 998877",
            "Rs 649.00 will be debited from your A/c XX1234 on 05-01-27 for NETFLIX mandate",
            "Your txn of Rs 500 on card XX1234 has been declined due to insufficient funds",
            "ASHA has requested Rs 500 from you. Rs 500 will be debited from A/c XX1234 on approval",
            "Get Rs 500000 credited to your account! You are pre-approved. Apply now",
            "Your payment of Rs.299 received. Thank you for recharging with us",
            "Your order worth Rs 450 is out for delivery",
            "hello debited",
    })
    void ignoresEverythingElse(String sms) {
        assertThat(BankAlert.read(sms)).isNull();
    }
}
