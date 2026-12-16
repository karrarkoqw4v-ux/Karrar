# تشغيل PyHost مجاناً وللأبد على Oracle Cloud (Always Free)

1. سجّل في https://signup.cloud.oracle.com (يطلب بطاقة للتحقق فقط، لا يخصم). اختر Home Region قريباً منك ولا تغيّرها لاحقاً.
2. Compute ← Instances ← Create instance:
   - Image: Ubuntu 22.04. Shape: VM.Standard.A1.Flex (Ampere) بـ 2 OCPU و12GB، أو VM.Standard.E2.1.Micro.
   - Networking: اترك "Assign a public IPv4". Add SSH keys: Generate → نزّل المفتاح الخاص.
   - تأكد أن الـ shape عليه علامة "Always Free-eligible".
3. افتح المنفذ: Instance ← Subnet ← Security List ← Add Ingress Rule: Source 0.0.0.0/0، TCP، Destination Port 8787.
4. ادخل بالـ SSH: `ssh -i المفتاح.key ubuntu@عنوان-IP-العام`
5. ثبّت:
   ```
   sudo iptables -I INPUT -p tcp --dport 8787 -j ACCEPT
   sudo apt-get update && sudo apt-get install -y git
   git clone --branch ccr-a3115199-ehhgzi https://github.com/karrarkoqw4v-ux/Karrar.git
   cd Karrar/bothost-server && sudo bash install.sh
   ```
   اكتب اسم المستخدم وكلمة السر عند السؤال (اختر كلمة سر جديدة ولا تشاركها).
6. افتح التطبيق وفي خانة الخادم اكتب: `http://عنوان-IP-العام:8787`
7. حافظ على نشاط الحساب (تسجيل دخول للوحة Oracle مرة كل فترة) كي لا يُسترجع الجهاز بسبب الخمول.
