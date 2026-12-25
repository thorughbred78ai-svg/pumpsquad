import os
import unittest
from unittest.mock import patch

os.environ["TELEGRAM_ALLOWED_CHAT_IDS"] = "123"
import bot


class BotTest(unittest.TestCase):
    def test_whitelist_and_id(self):
        state = {"subscriptions": {}}
        self.assertIn("未授權", bot.handle_text(999, "/status", state))
        self.assertIn("999", bot.handle_text(999, "/id", state))

    def test_help_lists_subscribe(self):
        self.assertIn("/subscribe", bot.handle_text(123, "/help", {"subscriptions": {}}))

    def test_push_only_new(self):
        state = {"subscriptions": {"123": {"keyword": "", "seen_ids": ["old"]}}}
        snap = {"ids": ["old", "new"], "summary": "摘要 summary"}
        with patch.object(bot, "snapshot", return_value=snap), \
             patch.object(bot, "save_state"):
            messages = bot.new_push_messages(state)
        self.assertEqual(len(messages), 1)
        self.assertIn("新增 1 項", messages[0][1])
        self.assertEqual(state["subscriptions"]["123"]["seen_ids"], ["old", "new"])
        # second run with same ids: dedup, no push
        with patch.object(bot, "snapshot", return_value=snap), \
             patch.object(bot, "save_state"):
            self.assertEqual(bot.new_push_messages(state), [])


if __name__ == "__main__":
    unittest.main()
