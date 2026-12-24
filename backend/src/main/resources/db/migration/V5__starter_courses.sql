-- Starter course content written for development. NOT expert reviewed.
insert into courses(slug,title,level,summary) values ('gardening-basics','Gardening for beginners','BEGINNER','Light, water and soil: the three things that decide whether a plant thrives.');
insert into lessons(course_id,position,title,body) select id,1,'Start with light','Watch your space for a day. Six or more hours of direct sun is full sun; three to six is partial; less is low light.

Choose plants for the light you have. A sun-loving tomato in a shaded corner will grow leggy and fruit poorly, however well you care for it.' from courses where slug='gardening-basics';
insert into lessons(course_id,position,title,body) select id,2,'Water by checking, not by calendar','Push a finger two or three centimetres into the soil. If it is dry, water slowly until it drains from the bottom. If it is damp, wait.

Small pots, wind and heat dry soil faster. Standing water under a pot can rot roots.' from courses where slug='gardening-basics';
insert into lessons(course_id,position,title,body) select id,3,'Soil and pots','A container mix needs to hold moisture and still drain. Garden soil alone packs down in pots; mixing it with compost and a coarse material such as cocopeat or sand helps.

Every pot needs a drainage hole.' from courses where slug='gardening-basics';
insert into quiz_questions(course_id,position,question,options,correct_index) select id,1,'How many hours of direct sun is usually called full sun?','Two or more|Six or more|Twelve or more',1 from courses where slug='gardening-basics';
insert into quiz_questions(course_id,position,question,options,correct_index) select id,2,'What is the best way to decide whether to water?','Water every morning|Check the soil with a finger|Wait until leaves fall',1 from courses where slug='gardening-basics';
insert into quiz_questions(course_id,position,question,options,correct_index) select id,3,'Why does a pot need a drainage hole?','So roots are not left waterlogged|To let light in|To make it lighter',0 from courses where slug='gardening-basics';
insert into courses(slug,title,level,summary) values ('home-composting','Composting at home','BEGINNER','Turn kitchen and garden waste into food for your soil.');
insert into lessons(course_id,position,title,body) select id,1,'Greens and browns','Compost needs nitrogen-rich greens such as vegetable peels and fresh cuttings, and carbon-rich browns such as dry leaves and plain cardboard.

Adding a generous layer of browns over each lot of greens reduces smell and flies.' from courses where slug='home-composting';
insert into lessons(course_id,position,title,body) select id,2,'Air and moisture','The pile should feel like a wrung-out sponge. Turn it every week or two to add air.

A sour or rotten smell usually means too wet or too little air: add browns and turn.' from courses where slug='home-composting';
insert into lessons(course_id,position,title,body) select id,3,'What to leave out','In a simple home bin, leave out meat, fish, dairy, oily food and pet waste. Do not add diseased plants, because a small pile may not get hot enough to kill the cause.

Compost is ready when it is dark, crumbly and smells earthy.' from courses where slug='home-composting';
insert into quiz_questions(course_id,position,question,options,correct_index) select id,1,'Which of these is a brown?','Dry leaves|Fruit peel|Fresh grass',0 from courses where slug='home-composting';
insert into quiz_questions(course_id,position,question,options,correct_index) select id,2,'Your bin smells sour. What helps most?','Add water|Add dry material and turn|Seal it tightly',1 from courses where slug='home-composting';
insert into quiz_questions(course_id,position,question,options,correct_index) select id,3,'Which should stay out of a simple home bin?','Vegetable peels|Meat|Dry leaves',1 from courses where slug='home-composting';
insert into courses(slug,title,level,summary) values ('neighbourhood-biodiversity','Biodiversity around you','BEGINNER','Notice and support the life sharing your neighbourhood.');
insert into lessons(course_id,position,title,body) select id,1,'What biodiversity means','Biodiversity is the variety of life: different species, variation within them, and the ecosystems they form.

Even a balcony can be visited by bees, butterflies, spiders and birds.' from courses where slug='neighbourhood-biodiversity';
insert into lessons(course_id,position,title,body) select id,2,'Helping pollinators','Grow a mix of plants that flower at different times, favour locally native species, offer shallow water with somewhere to land, and avoid spraying pesticides on flowers.

Butterflies also need host plants that their caterpillars can eat.' from courses where slug='neighbourhood-biodiversity';
insert into lessons(course_id,position,title,body) select id,3,'Observing responsibly','Watch without disturbing. Do not handle nests, collect wild animals or publish the location of rare species.

Not every open space needs trees: grasslands and wetlands are valuable habitats in their own right.' from courses where slug='neighbourhood-biodiversity';
insert into quiz_questions(course_id,position,question,options,correct_index) select id,1,'What do caterpillars need that nectar flowers may not provide?','Host plants|Bright lights|Gravel',0 from courses where slug='neighbourhood-biodiversity';
insert into quiz_questions(course_id,position,question,options,correct_index) select id,2,'You find a rare species. What should you avoid?','Noting the date|Publishing its exact location|Watching from a distance',1 from courses where slug='neighbourhood-biodiversity';
insert into quiz_questions(course_id,position,question,options,correct_index) select id,3,'Should a natural grassland always be planted with trees?','Yes|No, it is a habitat of its own',1 from courses where slug='neighbourhood-biodiversity';
