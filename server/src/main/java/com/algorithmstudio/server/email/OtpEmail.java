package com.algorithmstudio.server.email;

/** Matching text and HTML versions of an account verification email. */
public record OtpEmail(String subject, String textBody, String htmlBody) {
    public static OtpEmail create(String action, String code, long validityMinutes) {
        String subject = "[AlgoVisual] Mã xác nhận " + action;
        String introduction = "Chúng tôi nhận được yêu cầu " + action + " cho tài khoản AlgoVisual của bạn.";
        String instruction = "Nhập mã xác nhận sau trong ứng dụng để tiếp tục:";
        String expiry = "Mã có hiệu lực trong " + validityMinutes + " phút.";
        String privacy = "Không chia sẻ mã này với bất kỳ ai.";
        String unsolicited = "Nếu bạn không thực hiện yêu cầu này, hãy bỏ qua email này.";
        String text = introduction + "\n" + instruction + "\n\n" + code + "\n\n"
                + expiry + " " + privacy + "\n\n" + unsolicited;
        String html = """
                <!doctype html>
                <html lang="vi">
                <head>
                  <meta charset="UTF-8">
                  <meta name="viewport" content="width=device-width, initial-scale=1">
                  <title>%s</title>
                </head>
                <body style="margin:0;padding:0;background-color:#ffffff;color:#20232b;font-family:Arial,Helvetica,sans-serif;">
                  <table role="presentation" style="width:100%%;border-collapse:collapse;">
                    <tr><td align="center" style="padding:32px 16px;">
                      <table role="presentation" style="width:100%%;max-width:560px;border-collapse:collapse;text-align:left;">
                        <tr><td style="padding:0 0 24px;font-size:18px;font-weight:bold;color:#52609b;">AlgoVisual</td></tr>
                        <tr><td>
                          <h1 style="margin:0 0 20px;font-size:24px;line-height:1.3;">Xác nhận %s</h1>
                          <p style="margin:0 0 12px;font-size:16px;line-height:1.6;">%s</p>
                          <p style="margin:0 0 20px;font-size:16px;line-height:1.6;">%s</p>
                        </td></tr>
                        <tr><td style="padding:20px 24px;background-color:#f1f4f9;border-radius:12px;">
                          <p style="margin:0 0 8px;font-size:13px;color:#545d70;">Mã xác nhận của bạn</p>
                          <p dir="ltr" style="margin:0;font-family:Consolas,'Courier New',monospace;font-size:32px;line-height:1.4;font-weight:bold;letter-spacing:8px;color:#20232b;">%s</p>
                        </td></tr>
                        <tr><td style="padding:20px 0 0;">
                          <p style="margin:0 0 12px;font-size:15px;line-height:1.6;"><strong>%s</strong> %s</p>
                          <p style="margin:0;font-size:15px;line-height:1.6;color:#545d70;">%s</p>
                        </td></tr>
                        <tr><td style="padding:24px 0 0;">
                          <p style="margin:0;border-top:1px solid #e4e8f0;padding-top:16px;font-size:13px;line-height:1.6;color:#687185;">Email xác thực tự động từ AlgoVisual.</p>
                        </td></tr>
                      </table>
                    </td></tr>
                  </table>
                </body>
                </html>
                """.formatted(escape(subject), escape(action), escape(introduction), escape(instruction),
                escape(code), escape(expiry), escape(privacy), escape(unsolicited));
        return new OtpEmail(subject, text, html);
    }

    private static String escape(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }
}
