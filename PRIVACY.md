# Privacy / الخصوصية — Jahati / جهاتي

Jahati stores your contacts, call log and messages on your phone only. There is no account, and the app sends nothing to any server of ours.

جهاتي يحفظ جهات اتصالك وسجل مكالماتك ورسائلك على هاتفك فقط. لا يوجد حساب، والتطبيق لا يرسل أي شيء إلى خوادم تخصنا.

## What leaves the phone, and when / ما الذي يخرج من الهاتف، ومتى

1. **Number lookup (only when you tap it).** The number is sent to Bing (Microsoft) in a web search. Nothing else leaves the phone.
   **البحث عن الرقم (فقط عند الضغط عليه).** يُرسَل الرقم إلى بحث Bing (مايكروسوفت). ولا يخرج أي شيء آخر.

2. **Truecaller shortcut (only when you tap it).** The number is copied to your clipboard so you can paste it into Truecaller. Numbers starting with 0 are treated as Egyptian (+20).
   **اختصار تروكولر (فقط عند الضغط عليه).** يُنسَخ الرقم إلى الحافظة لتلصقه في تروكولر. الأرقام التي تبدأ بصفر تُعامَل كمصرية (+20).

3. **Verification codes.** A code found in an incoming SMS is shown in a notification, and can be copied to the clipboard automatically if you turn that on. Auto-copy is off by default (from version 9.70) and can be turned on in settings. The notification still shows the code, and the on-screen message no longer does.
   **أكواد التحقق.** يظهر الكود الموجود في رسالة واردة في إشعار، ويمكن نسخه إلى الحافظة تلقائيًا إذا شغّلت ذلك. النسخ التلقائي مغلق افتراضيًا (من الإصدار 9.70) ويمكن تشغيله من الإعدادات. الإشعار ما زال يعرض الكود، لكن الرسالة على الشاشة لم تعد تعرضه.

4. **Crash reports.** If the app crashes, the error trace is saved on your phone (`last_crash.txt`) and copied to your clipboard so you can send it to the developer. It can contain phone numbers. It is never sent automatically.
   **تقارير الأعطال.** عند تعطل التطبيق يُحفَظ تقرير الخطأ على هاتفك (`last_crash.txt`) ويُنسَخ إلى الحافظة لترسله للمطوّر. قد يحتوي على أرقام هواتف. ولا يُرسَل تلقائيًا أبدًا.

5. **Contacts sync.** When sync runs, Jahati turns on automatic contacts sync in Android for Google, Exchange and CardDAV accounts already on the phone and asks Android to sync now. The sync itself is done by Android and that account provider (for example Google), not by Jahati.
   **مزامنة جهات الاتصال.** عند المزامنة، يشغّل جهاتي المزامنة التلقائية في أندرويد لحسابات Google وExchange وCardDAV الموجودة على الهاتف ويطلب مزامنة فورية. المزامنة نفسها يجريها أندرويد ومزوّد الحساب (مثل Google) وليس جهاتي.
