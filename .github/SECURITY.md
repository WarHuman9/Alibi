# Security & Responsible Use Policy for Alibi

Alibi is an Android telecom dialer and call simulation application. Because Alibi handles sensitive system permissions—such as Telecom `ConnectionService`, Phone State, Call Logs, Microphone access, and Full-Screen Overlay Intents—security, user privacy, and responsible use are top priorities.

---

## 🔄 Supported Versions & Updates

Alibi is under active development and receives continuous updates. 

* **Always use the latest release:** Security fixes, bug patches, and Android OS compatibility updates are applied exclusively to the latest available release of Alibi.
* Before reporting a vulnerability or issue, please ensure you have updated to the **latest release** from the repository or official distribution channel.
* Legacy or outdated versions are not maintained and will not receive backported security patches.

---

## 🔒 Reporting a Vulnerability

If you discover a security vulnerability, unintended permission exposure, or privilege flaw in Alibi:

1. **Do NOT open a public GitHub issue.**
2. Report the vulnerability privately using **GitHub Private Vulnerability Reporting**:
   - Go to the **Security** tab of this repository ➔ Click **Report a vulnerability**.
3. Provide details including:
   - A description of the vulnerability and its potential impact.
   - Steps to reproduce or proof-of-concept (PoC).
   - The version of Alibi and Android OS/device environment tested.

We will review private reports promptly, acknowledge receipt within **48 hours**, and issue security fixes in subsequent releases.

---

## 🛡️ Data Privacy & On-Device Storage

* **100% Local & On-Device:** Alibi operates completely offline. We do not collect, transmit, back up, monitor, or store any user data, contacts, call logs, audio recordings, or simulation metadata on cloud servers or remote services of any kind.
* **User Data Responsibility:** All data created or managed within Alibi resides exclusively in your device's local storage. Users are solely responsible for maintaining their own device backups and data management.
* **Device Environment & Third-Party Software:** Android operating systems, manufacturer-specific skins (e.g., One UI, HyperOS), and third-party utility tools (such as storage cleaners, task killers, or backup managers) may independently modify, restrict, or clear app storage.
* **Data Loss & Corruption Disclaimer:** While maintainers continuously test and address core application logic issues, Alibi maintainers assume no liability or responsibility for data loss, corruption, or storage clearing resulting from device-level conditions, third-party software interference, or user modifications.

---

## ⚖️ Ethical, Responsible Use & Data Integrity

### 1. Emergency Calls Warning
* **NEVER use Alibi for emergency calls.** Alibi must never be used to simulate, intercept, test, or dial emergency numbers (such as 911, 112, 999, 101, or local public safety access points).
* Always use your device’s native carrier dialer for real emergency calls. Alibi maintainers assume zero responsibility or liability for any emergency service interactions.

### 2. Prohibited Uses & Misuse Prevention
Alibi is designed strictly for personal safety, privacy preservation, demonstration, and personal convenience (such as simulated exit calls). Alibi must **NOT** be used for:
* Fraud, deceptive impersonation, or illegal caller ID spoofing.
* Harassment, stalking, or any unlawful behavior without consent and respect for local laws.
* Falsifying, altering, or manipulating call history or simulation artifacts for fraudulent claims, legal deception, or misleading third parties.
* Interfering with public telecommunications networks or third-party telecom services.

### 3. User Accountability & Data Manipulation
Maintainers maintain the right to refuse support for issues arising from user-side database tampering, unauthorized app modifications, or intentional data manipulation. Users remain fully accountable for their use of simulated call features and any legal or ethical consequences of data generated or altered through the app.

---

## 📜 License & Commercial Discretion

Alibi is licensed under the **[PolyForm Noncommercial License 1.0.0](https://polyformproject.org/licenses/noncommercial/1.0.0)** (see [`LICENSE`](../LICENSE)).

* **Non-Commercial Scope:** You may use, inspect, and modify Alibi for personal, educational, and non-commercial purposes. Any commercial use, commercial distribution, or embedding of Alibi into paid products/services without explicit licensor permission is prohibited under the terms of the PolyForm Noncommercial License.
* **Disclaimer of Liability:** Alibi is provided "AS IS", without warranty of any kind. Users are solely responsible for ensuring their use of the application complies with local telecommunication regulations, privacy laws, and law enforcement guidelines in their jurisdiction.
