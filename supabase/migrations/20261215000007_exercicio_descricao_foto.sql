-- LR-FIT — RF16: ver como fazer o exercicio.
-- Descricao curta (posicao, movimento, erro mais comum) e foto do aparelho nos exercicios da usuaria.

alter table public.exercicio
  add column descricao text check (descricao is null or char_length(descricao) <= 600),
  add column foto_path text;

comment on column public.exercicio.foto_path is
  'Caminho no bucket fotos-exercicio (<usuario_id>/<arquivo>). So em exercicios da usuaria.';

-- Bucket privado das fotos de aparelho; mesmas regras dos outros: cada usuaria so ve a propria pasta.
insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values ('fotos-exercicio', 'fotos-exercicio', false, 5242880, array['image/jpeg'])
on conflict (id) do nothing;

drop policy arquivos_proprios_select on storage.objects;
drop policy arquivos_proprios_insert on storage.objects;
drop policy arquivos_proprios_update on storage.objects;
drop policy arquivos_proprios_delete on storage.objects;

create policy arquivos_proprios_select on storage.objects
  for select to authenticated
  using (bucket_id in ('fichas-pdf', 'fotos-progresso', 'fotos-exercicio')
         and (storage.foldername(name))[1] = (select auth.uid())::text);

create policy arquivos_proprios_insert on storage.objects
  for insert to authenticated
  with check (bucket_id in ('fichas-pdf', 'fotos-progresso', 'fotos-exercicio')
              and (storage.foldername(name))[1] = (select auth.uid())::text);

create policy arquivos_proprios_update on storage.objects
  for update to authenticated
  using (bucket_id in ('fichas-pdf', 'fotos-progresso', 'fotos-exercicio')
         and (storage.foldername(name))[1] = (select auth.uid())::text);

create policy arquivos_proprios_delete on storage.objects
  for delete to authenticated
  using (bucket_id in ('fichas-pdf', 'fotos-progresso', 'fotos-exercicio')
         and (storage.foldername(name))[1] = (select auth.uid())::text);

-- Descricoes do catalogo (as mesmas estao no fim do seed.sql para o banco local).
update public.exercicio e set descricao = d.descricao
from (values
  ('Supino reto com barra', 'Deitado no banco, pés no chão e escápulas encaixadas. Desça a barra até a linha do peito e empurre para cima. Erro comum: tirar o quadril do banco ou quicar a barra no peito.'),
  ('Supino reto com halteres', 'Deitado no banco, halteres na altura do peito com os cotovelos a uns 45° do corpo. Empurre para cima aproximando os halteres. Erro comum: abrir demais os cotovelos.'),
  ('Supino inclinado com barra', 'Banco inclinado entre 30° e 45°. Desça a barra até a parte de cima do peito e empurre. Erro comum: inclinar demais o banco, o que passa o trabalho para o ombro.'),
  ('Supino inclinado com halteres', 'Banco inclinado entre 30° e 45°, halteres ao lado da parte de cima do peito. Empurre para cima e desça com controle. Erro comum: descer pouco e encurtar o movimento.'),
  ('Supino na máquina', 'Ajuste o banco para as pegadas ficarem na altura do meio do peito. Empurre à frente sem travar os cotovelos e volte devagar. Erro comum: tirar as costas do encosto.'),
  ('Crucifixo com halteres', 'Deitado no banco, braços estendidos acima do peito e cotovelos levemente dobrados. Abra os braços em arco até sentir o peito alongar e feche. Erro comum: dobrar os cotovelos e virar um supino.'),
  ('Voador (peck deck)', 'Sentado com as costas no encosto e os braços nas almofadas ou pegadas. Feche os braços à frente do peito e volte devagar. Erro comum: banco baixo demais, com os ombros acima das mãos.'),
  ('Crossover no cabo', 'Em pé entre as polias, tronco levemente inclinado à frente. Traga as mãos em arco até se encontrarem à frente do corpo. Erro comum: puxar com os braços dobrando os cotovelos.'),
  ('Flexão de braço', 'Mãos um pouco mais abertas que os ombros, corpo reto da cabeça aos pés. Desça o peito até perto do chão e empurre. Erro comum: deixar o quadril cair.'),
  ('Puxada alta pegada aberta', 'Sentado com as coxas presas, pegada aberta na barra. Puxe a barra até a parte de cima do peito levando os cotovelos para baixo. Erro comum: jogar o tronco para trás para puxar.'),
  ('Puxada alta pegada fechada', 'Sentado com as coxas presas, pegada no triângulo. Puxe até o peito com os cotovelos junto ao corpo. Erro comum: encolher os ombros em vez de puxar com as costas.'),
  ('Barra fixa', 'Pendurado na barra, pegada na largura dos ombros ou um pouco mais aberta. Suba até o queixo passar da barra e desça até esticar os braços. Erro comum: balançar o corpo para subir.'),
  ('Remada curvada com barra', 'Em pé, tronco inclinado à frente com a coluna reta e joelhos levemente dobrados. Puxe a barra até o umbigo e desça com controle. Erro comum: arredondar a lombar.'),
  ('Remada unilateral com halter', 'Um joelho e uma mão apoiados no banco, costas retas. Puxe o halter até o quadril com o cotovelo junto ao corpo. Erro comum: girar o tronco para subir o peso.'),
  ('Remada baixa no cabo', 'Sentado, pés apoiados e joelhos levemente dobrados. Puxe a pegada até o abdômen juntando as escápulas. Erro comum: balançar o tronco para frente e para trás.'),
  ('Remada na máquina', 'Peito apoiado na almofada, pegadas à frente. Puxe levando os cotovelos para trás e junte as escápulas. Erro comum: tirar o peito do apoio.'),
  ('Pulldown com braços estendidos', 'Em pé de frente para a polia alta, braços quase estendidos. Leve a barra ou a corda em arco até as coxas. Erro comum: dobrar os cotovelos e virar um tríceps.'),
  ('Encolhimento com halteres', 'Em pé, halteres ao lado do corpo. Suba os ombros em direção às orelhas, segure um instante e desça. Erro comum: girar os ombros.'),
  ('Desenvolvimento com halteres', 'Sentado com as costas apoiadas, halteres na altura das orelhas. Empurre para cima até quase esticar os braços. Erro comum: arquear demais a lombar.'),
  ('Desenvolvimento na máquina', 'Ajuste o banco para as pegadas ficarem na altura dos ombros. Empurre para cima e volte devagar. Erro comum: tirar as costas do encosto.'),
  ('Elevação lateral', 'Em pé, halteres ao lado do corpo e cotovelos levemente dobrados. Suba os braços pelas laterais até a altura dos ombros. Erro comum: usar impulso do corpo ou subir acima dos ombros.'),
  ('Elevação frontal', 'Em pé, halteres à frente das coxas. Suba os braços à frente até a altura dos ombros e desça devagar. Erro comum: balançar o tronco para trás.'),
  ('Crucifixo invertido', 'Sentado de frente para o encosto do voador, braços à frente. Abra os braços para trás até a linha dos ombros. Erro comum: puxar com as costas em vez do ombro de trás.'),
  ('Rosca direta com barra', 'Em pé, barra com pegada por baixo na largura dos ombros. Dobre os cotovelos subindo a barra sem mexer os braços. Erro comum: jogar o tronco para trás.'),
  ('Rosca alternada com halteres', 'Em pé ou sentado, halteres ao lado do corpo. Suba um braço de cada vez girando a palma para cima. Erro comum: levar o cotovelo para frente.'),
  ('Rosca martelo', 'Em pé, halteres ao lado do corpo com as palmas viradas uma para a outra. Dobre os cotovelos mantendo essa pegada. Erro comum: balançar o corpo.'),
  ('Rosca Scott', 'Sentado no banco Scott, a parte de trás dos braços apoiada na almofada. Suba a barra dobrando os cotovelos e desça até quase esticar. Erro comum: tirar os braços do apoio.'),
  ('Rosca no cabo', 'Em pé de frente para a polia baixa, pegada por baixo. Dobre os cotovelos mantendo-os junto ao corpo. Erro comum: dar um passo para trás e puxar com o corpo.'),
  ('Tríceps na polia (corda)', 'Em pé de frente para a polia alta, cotovelos junto ao corpo. Estenda os braços para baixo abrindo a corda no final. Erro comum: afastar os cotovelos do corpo.'),
  ('Tríceps testa', 'Deitado no banco, barra acima do peito. Dobre só os cotovelos levando a barra até perto da testa e estenda. Erro comum: abrir os cotovelos.'),
  ('Tríceps francês', 'Sentado ou em pé, halter seguro com as duas mãos acima da cabeça. Desça o halter atrás da cabeça dobrando os cotovelos e suba. Erro comum: abrir os cotovelos para os lados.'),
  ('Mergulho no banco', 'Mãos no banco atrás do corpo, pernas à frente. Desça dobrando os cotovelos até uns 90° e suba. Erro comum: descer demais e forçar o ombro.'),
  ('Rosca de punho', 'Sentado, antebraços apoiados nas coxas e punhos para fora do joelho. Suba e desça a barra só com os punhos. Erro comum: mexer os antebraços.'),
  ('Agachamento livre', 'Barra apoiada no alto das costas, pés na largura dos ombros. Desça como quem senta numa cadeira, com o peito aberto, e suba. Erro comum: joelhos fechando para dentro ou calcanhar saindo do chão.'),
  ('Agachamento no Smith', 'Barra do Smith apoiada nas costas, pés um pouco à frente do corpo. Desça dobrando joelhos e quadril e suba. Erro comum: pés muito para trás, forçando o joelho.'),
  ('Leg press 45°', 'Costas e quadril apoiados, pés na plataforma na largura dos ombros. Desça até os joelhos chegarem perto de 90° e empurre. Erro comum: tirar o quadril do banco ou travar os joelhos no final.'),
  ('Cadeira extensora', 'Sentado com o joelho alinhado ao eixo da máquina e o rolo sobre o tornozelo. Estenda as pernas e desça devagar. Erro comum: subir com impulso e soltar o peso na descida.'),
  ('Afundo com halteres', 'Em pé, halteres ao lado do corpo. Dê um passo à frente e desça até os dois joelhos ficarem perto de 90°. Erro comum: joelho da frente indo para dentro.'),
  ('Agachamento búlgaro', 'Pé de trás apoiado no banco, pé da frente bem à frente. Desça dobrando a perna da frente e suba. Erro comum: pé da frente perto demais do banco.'),
  ('Cadeira flexora', 'Sentado com o joelho alinhado ao eixo e o rolo atrás do tornozelo. Dobre os joelhos puxando o rolo para baixo e volte devagar. Erro comum: tirar o quadril do banco.'),
  ('Mesa flexora', 'Deitado de bruços com o rolo atrás dos tornozelos. Dobre os joelhos trazendo o rolo em direção ao glúteo. Erro comum: levantar o quadril da mesa.'),
  ('Stiff com barra', 'Em pé, joelhos levemente dobrados. Desça a barra junto às pernas levando o quadril para trás com a coluna reta. Erro comum: arredondar as costas.'),
  ('Levantamento terra', 'Barra no chão junto às canelas, coluna reta. Suba estendendo quadril e joelhos juntos, com a barra perto do corpo. Erro comum: arredondar a lombar ou afastar a barra do corpo.'),
  ('Elevação pélvica', 'Costas apoiadas no banco, barra sobre o quadril e pés no chão. Suba o quadril até o corpo ficar reto e contraia o glúteo. Erro comum: arquear a lombar no topo.'),
  ('Glúteo no cabo (coice)', 'Tornozeleira presa à polia baixa, tronco levemente inclinado. Leve a perna para trás estendendo o quadril. Erro comum: arquear a lombar para subir mais a perna.'),
  ('Cadeira abdutora', 'Sentado, almofadas por fora dos joelhos. Abra as pernas e volte devagar. Erro comum: soltar o peso na volta.'),
  ('Cadeira adutora', 'Sentado, almofadas por dentro dos joelhos. Feche as pernas e volte devagar. Erro comum: abrir mais do que a flexibilidade permite.'),
  ('Panturrilha em pé', 'Ponta dos pés na plataforma e calcanhares para fora. Suba na ponta dos pés o mais alto possível e desça até alongar. Erro comum: dobrar os joelhos para ajudar.'),
  ('Panturrilha sentado', 'Sentado, almofada sobre os joelhos e ponta dos pés na plataforma. Suba os calcanhares e desça até alongar. Erro comum: movimento curto e rápido.'),
  ('Abdominal supra', 'Deitado, joelhos dobrados e pés no chão. Suba o tronco tirando as escápulas do chão e desça devagar. Erro comum: puxar o pescoço com as mãos.'),
  ('Abdominal infra', 'Deitado, mãos ao lado do corpo ou sob o quadril. Suba as pernas até o quadril sair um pouco do chão e desça sem encostar. Erro comum: arquear a lombar na descida.'),
  ('Prancha', 'Apoio nos antebraços e na ponta dos pés, corpo reto da cabeça aos pés. Mantenha a posição contraindo o abdômen. Erro comum: quadril alto ou caído.'),
  ('Abdominal oblíquo', 'Deitado, mãos atrás da cabeça. Leve o cotovelo em direção ao joelho oposto, alternando os lados. Erro comum: puxar a cabeça em vez de girar o tronco.'),
  ('Extensão lombar no banco', 'No banco romano, quadril apoiado e pés presos. Desça o tronco e suba até ficar alinhado com as pernas. Erro comum: subir além da linha do corpo.')
) as d(nome, descricao)
where e.nome = d.nome and e.usuario_id is null;
