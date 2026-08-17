<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width, initial-scale=1.0">
<title>Your One-Time Password</title>
</head>
<body style="margin:0; padding:0; background-color:#eef1f6; font-family: Arial, 'Helvetica Neue', Helvetica, sans-serif;">
  <table role="presentation" width="100%" cellpadding="0" cellspacing="0" style="background-color:#eef1f6; padding:48px 16px;">
    <tr>
      <td align="center">
        <table role="presentation" width="520" cellpadding="0" cellspacing="0" style="max-width:520px; width:100%; background-color:#ffffff; border-radius:14px; box-shadow:0 24px 48px rgba(15, 33, 68, 0.14), 0 4px 10px rgba(15, 33, 68, 0.08); overflow:hidden;">

          <!-- Header band -->
          <tr>
            <td style="background:#0b1f3a; padding:34px 36px;">
              <table role="presentation" cellpadding="0" cellspacing="0">
                <tr>
                  <!-- Logo mark: rail track monogram -->
                  <td style="width:46px; padding-right:14px;" valign="middle">
                    <table role="presentation" cellpadding="0" cellspacing="0" width="46" height="46" style="background:#142c52; border-radius:50%; box-shadow:0 6px 14px rgba(37, 99, 235, 0.4);">
                      <tr>
                        <td align="center" valign="middle" style="height:46px;">
                          <table role="presentation" cellpadding="0" cellspacing="0">
                            <tr>
                              <td style="width:5px; height:20px; background:#5b9dff; border-radius:2px;"></td>
                              <td style="width:4px;"></td>
                              <td style="width:5px; height:26px; background:#e8edf7; border-radius:2px;"></td>
                              <td style="width:4px;"></td>
                              <td style="width:5px; height:16px; background:#5b9dff; border-radius:2px;"></td>
                            </tr>
                          </table>
                        </td>
                      </tr>
                    </table>
                  </td>
                  <!-- Wordmark -->
                  <td valign="middle">
                    <p style="margin:0; font-size:20px; font-weight:700; color:#f5f7fb; letter-spacing:0.3px;">Rail<span style="color:#5b9dff;">Connect</span></p>
                    <p style="margin:2px 0 0 0; font-size:10.5px; font-weight:600; color:#7e93b8; letter-spacing:2px; text-transform:uppercase;">Journeys, Simplified</p>
                  </td>
                </tr>
              </table>
            </td>
          </tr>

          <!-- Body -->
          <tr>
            <td style="padding:40px 36px 0 36px;">
              <p style="font-size:11px; font-weight:700; color:#2563eb; letter-spacing:1.5px; text-transform:uppercase; margin:0 0 10px 0;">Authentication Code</p>
              <h1 style="font-family:Arial, 'Helvetica Neue', Helvetica, sans-serif; font-size:24px; font-weight:700; color:#0b1f3a; margin:0 0 18px 0; line-height:1.3;">Your One-Time Password</h1>
              <p style="font-size:14.5px; line-height:1.7; color:#2d3748; margin:0 0 8px 0;">
                Hello <strong style="color:#0b1f3a;">{{name}}</strong>,
              </p>
              <p style="font-size:14.5px; line-height:1.7; color:#2d3748; margin:0 0 24px 0;">
                Use the one-time verification code below to complete your RailConnect request:
              </p>
            </td>
          </tr>

          <!-- OTP Box -->
          <tr>
            <td style="padding:0 36px 8px 36px;" align="center">
              <table role="presentation" cellpadding="0" cellspacing="0" style="background:#f0f7ff; border:2px dashed #5b9dff; border-radius:10px; padding:18px 36px; text-align:center;">
                <tr>
                  <td>
                    <span style="font-size:32px; font-weight:800; color:#0b1f3a; letter-spacing:8px; font-family:'Courier New', Courier, monospace;">
                      {{otp}}
                    </span>
                  </td>
                </tr>
              </table>
            </td>
          </tr>

          <!-- Footer note -->
          <tr>
            <td style="padding:28px 36px 32px 36px;">
              <table role="presentation" width="100%" cellpadding="0" cellspacing="0" style="background:#f7f9fc; border-radius:8px;">
                <tr>
                  <td style="padding:14px 16px;">
                    <p style="font-size:12px; color:#8291a8; line-height:1.6; margin:0;">
                      &#9202; This code is valid for <strong style="color:#0b1f3a;">5 minutes</strong>. Never share your OTP with anyone, including RailConnect staff.
                    </p>
                  </td>
                </tr>
              </table>
            </td>
          </tr>

        </table>

        <!-- Bottom footer (outside card) -->
        <table role="presentation" width="520" cellpadding="0" cellspacing="0" style="max-width:520px; width:100%;">
          <tr>
            <td style="padding:26px 36px; text-align:center;">
              <p style="font-size:11.5px; color:#a0aec0; margin:0; letter-spacing:0.2px;">
                &copy; 2026 RailConnect &middot; Book smarter, travel farther
              </p>
            </td>
          </tr>
        </table>

      </td>
    </tr>
  </table>
</body>
</html>
