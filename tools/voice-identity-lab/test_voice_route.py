import unittest
from voice_route import Dialect as D,Role,route,chapter_plan,dialect_hint,render_allowed
class RoutingTests(unittest.TestCase):
    def setUp(self):
        self.n=Role("narrator",0);self.a=Role("layla",3);self.b=Role("omar",6)
    def test_mixed_keeps_exact_spans_and_voice(self):
        text="في صباحٍ هادئ، فتحت meeting notes ثم بدأت القراءة."
        p=route(text,self.a,D.MSA)
        self.assertEqual(''.join(x.text for x in p),text)
        self.assertEqual([x.dialect for x in p],[D.MSA,D.ENGLISH,D.MSA])
        self.assertEqual({x.voice for x in p},{"3"})
        self.assertTrue(render_allowed(p))
    def test_no_silent_egyptian_as_msa(self):
        p=route("عايز أفتح الـ meeting دلوقتي.",self.a,D.EGYPTIAN)
        self.assertEqual(p[0].status,"blocked_egyptian_not_approved")
        self.assertFalse(render_allowed(p))
        self.assertEqual(p[1].voice,"3")
    def test_no_fake_identity_bridge(self):
        p=route("ازيك!",Role("layla",3,"arzcs_female"),D.EGYPTIAN,approved_egyptian=True)
        self.assertEqual(p[0].status,"unverified_identity_bridge")
        self.assertFalse(render_allowed(p))
    def test_character_consistent_unassigned_narrator(self):
        rows=[("layla","أهلا بك.",D.MSA),("omar","Good morning.",D.MSA),("layla","Nice to see you.",D.MSA),("unknown","قال بصوت واضح.",D.MSA)]
        p=chapter_plan(rows,{"layla":self.a,"omar":self.b},self.n)
        self.assertEqual([x[1][0].voice for x in p],["3","6","3","0"])
        self.assertEqual(p[-1][0],"unassigned_narrator")
    def test_dialect_hints_are_not_guesses(self):
        self.assertEqual(dialect_hint("أنا هنا"),(D.UNKNOWN,))
        self.assertEqual(dialect_hint("عايز أروح دلوقتي"),(D.EGYPTIAN,))
        self.assertEqual(dialect_hint("هذه هي الطريقة التي نريدها"),(D.MSA,))
        self.assertEqual(dialect_hint("هذه اللي عايز أقوله"),(D.EGYPTIAN,D.MSA))
    def test_unknown_script_and_empty_does_not_render(self):
        self.assertFalse(render_allowed(route("中文",self.n,D.MSA)))
        self.assertFalse(render_allowed(route("",self.n,D.MSA)))
    def test_no_text_loss_with_numbers_punctuation(self):
        text="«الـ Zoom 15»، الساعة 3."
        p=route(text,self.n,D.EGYPTIAN)
        self.assertEqual(''.join(s.text for s in p),text)
        self.assertEqual([(s.start,s.end) for s in p],[(0,5),(5,15),(15,len(text))])
    def test_invalid_sid(self):
        with self.assertRaises(ValueError): route("hello",Role("invalid",10),D.MSA)
if __name__=="__main__": unittest.main()
