package com.pickong.creator.application.port.out;

/** 정산 계좌번호 암호화. 구현은 키와 계좌번호를 로그나 예외 문구에 넣지 않습니다. */
public interface EncryptionPort {

    record Ciphertext(byte[] value, byte[] iv) {
    }

    Ciphertext encrypt(String plaintext);

    String decrypt(byte[] ciphertext, byte[] iv);
}
