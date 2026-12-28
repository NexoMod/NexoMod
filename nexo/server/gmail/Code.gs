// Secret removed. Use the same value as MAIL_KEY.
const KEY = 'YOUR_MAIL_KEY';

function doPost(e) {
  const d = JSON.parse(e.postData.contents);
  if (d.key !== KEY) return ContentService.createTextOutput('no');
  MailApp.sendEmail(d.email, 'Your Nexo verification code',
    'Hi, ' + d.nick + '!\n\nYour code: ' + d.code + '\nIt is valid for 10 minutes.\n\nIf you didn\'t request this, you can ignore this email.');
  return ContentService.createTextOutput('ok');
}